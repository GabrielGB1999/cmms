package com.grash.service;

import com.grash.dto.SuccessResponse;
import com.grash.dto.imports.ImportResponse;
import com.grash.model.Company;
import com.grash.model.OwnUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AsyncImportServiceTest {
    private final UserService userService = mock(UserService.class);
    private final SimpMessageSendingOperations messagingTemplate = mock(SimpMessageSendingOperations.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final AsyncImportService service = new AsyncImportService(userService, messagingTemplate,
            new TransactionTemplate(transactionManager));
    private final UUID uuid = UUID.randomUUID();
    private final ImportResponse imported = ImportResponse.builder().created(1).updated(0).build();

    @BeforeEach
    void setUp() {
        OwnUser user = new OwnUser();
        user.setCompany(new Company());
        when(userService.findById(5L)).thenReturn(Optional.of(user));
    }

    private void verifyOnlyMessage(Object result) {
        verify(messagingTemplate).convertAndSend("/notifications/5/imports/" + uuid, result);
        verifyNoMoreInteractions(messagingTemplate);
    }

    @Test
    void reportsSuccessOnlyAfterTheCommit() {
        service.importRows(5L, uuid, List.of("row"), (rows, company) -> imported);

        InOrder inOrder = inOrder(transactionManager, messagingTemplate);
        inOrder.verify(transactionManager).commit(any());
        inOrder.verify(messagingTemplate).convertAndSend("/notifications/5/imports/" + uuid, (Object) imported);
        verifyNoMoreInteractions(messagingTemplate);
    }

    @Test
    void reportsAFailedCommit() {
        doThrow(new IllegalStateException("commit failed")).when(transactionManager).commit(any());

        service.importRows(5L, uuid, List.of("row"), (rows, company) -> imported);

        verifyOnlyMessage(new SuccessResponse(false, "commit failed"));
    }

    @Test
    void reportsAndRollsBackEvenAnError() {
        service.importRows(5L, uuid, List.of("row"), (rows, company) -> {
            throw new OutOfMemoryError("heap");
        });

        verify(transactionManager).rollback(any());
        verifyOnlyMessage(new SuccessResponse(false, "heap"));
    }
}
