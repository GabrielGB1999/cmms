package com.grash.service;

import com.grash.dto.SuccessResponse;
import com.grash.factory.StorageServiceFactory;
import com.grash.model.OwnUser;
import com.grash.utils.Helper;
import com.grash.utils.MultipartFileImpl;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiFunction;

@Service
@RequiredArgsConstructor
@Slf4j
public class AsyncExportService {
    private static final int PAGE_SIZE = 100;

    private final UserService userService;
    private final StorageServiceFactory storageServiceFactory;
    private final SimpMessageSendingOperations messagingTemplate;
    private final EntityManager entityManager;

    @FunctionalInterface
    public interface CsvWriter<T> {
        void write(Collection<T> rows, Writer writer, Locale locale, String csvSeparator, boolean includeHeaders);
    }

    // REPEATABLE_READ: all pages come from one snapshot, so concurrent deletes can't make a page skip rows.
    @Async("backgroundJobExecutor")
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public <T> void export(Long userId, UUID uuid, String fileName, String folder,
                           BiFunction<Long, Pageable, Slice<T>> findPage, CsvWriter<T> csvWriter) {
        SuccessResponse result;
        try {
            OwnUser user = userService.findById(userId).orElseThrow();
            Long companyId = user.getCompany().getId();
            Locale locale = Helper.getLocale(user);
            String csvSeparator =
                    user.getCompany().getCompanySettings().getGeneralPreferences().getCsvSeparator();

            ByteArrayOutputStream target = new ByteArrayOutputStream();
            Writer writer = new OutputStreamWriter(target, StandardCharsets.UTF_8);
            // Byte order mark: without it Excel and our own import page misread accented letters.
            writer.write('\uFEFF');
            Pageable pageable = PageRequest.of(0, PAGE_SIZE, Sort.by("id"));
            Slice<T> page;
            do {
                page = findPage.apply(companyId, pageable);
                csvWriter.write(page.getContent(), writer, locale, csvSeparator, pageable.getPageNumber() == 0);
                // Otherwise every exported row stays in memory until the end.
                entityManager.clear();
                pageable = pageable.next();
            } while (page.hasNext());

            String url = storageServiceFactory.getStorageService().uploadAndSign(
                    new MultipartFileImpl(target.toByteArray(), fileName), companyId + "/exports/" + folder);
            result = new SuccessResponse(true, url);
        } catch (Throwable e) { // even an OutOfMemoryError: the user is waiting for an answer
            log.error("Export of {} failed for user {}", folder, userId, e);
            result = new SuccessResponse(false, e.getMessage());
        }
        messagingTemplate.convertAndSend("/notifications/" + userId + "/exports/" + uuid, result);
    }
}
