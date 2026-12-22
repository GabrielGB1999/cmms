package com.grash.service;

import com.grash.dto.SuccessResponse;
import com.grash.dto.imports.ImportResponse;
import com.grash.model.Company;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

@Service
@RequiredArgsConstructor
@Slf4j
public class AsyncImportService {

    private final UserService userService;
    private final SimpMessageSendingOperations messagingTemplate;
    private final TransactionTemplate transactionTemplate;

    // The template rather than @Transactional: the import must be committed before success is reported.
    @Async("backgroundJobExecutor")
    public <T> void importRows(Long userId, UUID uuid, List<T> toImport,
                               BiFunction<List<T>, Company, ImportResponse> importer) {
        Object result;
        try {
            result = transactionTemplate.execute(status ->
                    importer.apply(toImport, userService.findById(userId).orElseThrow().getCompany()));
        } catch (Throwable e) { // even an OutOfMemoryError: the user is waiting for an answer
            log.error("Import failed for user {}", userId, e);
            result = new SuccessResponse(false, e.getMessage());
        }
        messagingTemplate.convertAndSend("/notifications/" + userId + "/imports/" + uuid, result);
    }
}
