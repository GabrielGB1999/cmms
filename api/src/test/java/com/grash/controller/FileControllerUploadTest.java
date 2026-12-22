package com.grash.controller;

import com.grash.factory.StorageServiceFactory;
import com.grash.mapper.FileMapper;
import com.grash.model.File;
import com.grash.model.OwnUser;
import com.grash.model.enums.FileType;
import com.grash.model.enums.PermissionEntity;
import com.grash.model.enums.PlanFeatures;
import com.grash.service.FileService;
import com.grash.service.StorageService;
import com.grash.service.TaskService;
import com.grash.service.UserService;
import com.grash.utils.MultipartFileImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.multipart.MultipartFile;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Without the saved path every list silently falls back to the full image, so nothing else would notice. */
class FileControllerUploadTest {

    private File savedAfterUploadAs(FileType type) {
        OwnUser user = mock(OwnUser.class, RETURNS_DEEP_STUBS);
        when(user.getCompany().getId()).thenReturn(1L);
        when(user.getRole().getCreatePermissions()).thenReturn(Set.of(PermissionEntity.FILES));
        when(user.getCompany().getSubscription().getSubscriptionPlan().getFeatures())
                .thenReturn(Set.of(PlanFeatures.FILE));
        UserService userService = mock(UserService.class);
        when(userService.whoami(any())).thenReturn(user);
        StorageServiceFactory storageServiceFactory = mock(StorageServiceFactory.class);
        when(storageServiceFactory.getStorageService()).thenReturn(mock(StorageService.class));
        FileService fileService = mock(FileService.class);
        when(fileService.uploadThumbnail(any(), eq("company 1"))).thenReturn("company 1/x thumbnail.jpg");

        new FileController(storageServiceFactory, fileService, userService, mock(TaskService.class),
                mock(FileMapper.class)).handleFileUpload(
                new MultipartFile[]{new MultipartFileImpl(new byte[]{1}, "photo.jpg")}, "false", null, type, null);

        ArgumentCaptor<File> saved = ArgumentCaptor.forClass(File.class);
        verify(fileService).create(saved.capture());
        return saved.getValue();
    }

    @Test
    void anImageIsSavedWithItsThumbnail() {
        assertEquals("company 1/x thumbnail.jpg", savedAfterUploadAs(FileType.IMAGE).getThumbnailPath());
    }

    @Test
    void anyOtherFileIsSavedWithoutOne() {
        assertNull(savedAfterUploadAs(FileType.OTHER).getThumbnailPath());
    }
}
