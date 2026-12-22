package com.grash.service;

import com.grash.dto.SuccessResponse;
import com.grash.factory.StorageServiceFactory;
import com.grash.model.Company;
import com.grash.model.CompanySettings;
import com.grash.model.GeneralPreferences;
import com.grash.model.OwnUser;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AsyncExportServiceTest {
    private final UserService userService = mock(UserService.class);
    private final StorageServiceFactory storageServiceFactory = mock(StorageServiceFactory.class);
    private final StorageService storageService = mock(StorageService.class);
    private final SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final AsyncExportService service =
            new AsyncExportService(userService, storageServiceFactory, messagingTemplate, entityManager);
    private final UUID uuid = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        GeneralPreferences preferences = new GeneralPreferences();
        preferences.setCsvSeparator(";");
        CompanySettings settings = new CompanySettings();
        settings.setGeneralPreferences(preferences);
        Company company = new Company();
        company.setId(8L);
        company.setCompanySettings(settings);
        OwnUser user = new OwnUser();
        user.setId(5L);
        user.setCompany(company);
        when(userService.findById(5L)).thenReturn(Optional.of(user));
        when(storageServiceFactory.getStorageService()).thenReturn(storageService);
    }

    private Slice<String> page(Long companyId, Pageable pageable) {
        assertEquals(8L, companyId);
        int number = pageable.getPageNumber();
        return new SliceImpl<>(List.of("row" + number), pageable, number < 2);
    }

    private void write(Collection<String> rows, Writer writer, Locale locale, String separator, boolean headers) {
        try {
            writer.write((headers ? "header" + separator : "") + String.join("", rows) + separator);
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void writesEveryPageWithOneHeaderAndTellsOnlyTheRequester() throws IOException {
        when(storageService.uploadAndSign(any(), eq("8/exports/things"))).thenReturn("https://signed");

        service.export(5L, uuid, "Things.csv", "things", this::page, this::write);

        ArgumentCaptor<MultipartFile> file = ArgumentCaptor.forClass(MultipartFile.class);
        verify(storageService).uploadAndSign(file.capture(), any());
        assertEquals("\uFEFFheader;row0;row1;row2;", new String(file.getValue().getBytes(), StandardCharsets.UTF_8));
        verify(entityManager, times(3)).clear();
        verify(messagingTemplate).convertAndSend("/notifications/5/exports/" + uuid,
                (Object) new SuccessResponse(true, "https://signed"));
        verifyNoMoreInteractions(messagingTemplate);
    }

    @Test
    void reportsAFailure() {
        when(storageService.uploadAndSign(any(), any())).thenThrow(new RuntimeException("storage down"));

        service.export(5L, uuid, "Things.csv", "things", this::page, this::write);

        verify(messagingTemplate).convertAndSend("/notifications/5/exports/" + uuid,
                (Object) new SuccessResponse(false, "storage down"));
    }
}
