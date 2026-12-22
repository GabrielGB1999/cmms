package com.grash.service;

import com.grash.dto.FileThumbnailDTO;
import com.grash.exception.CustomException;
import com.grash.factory.StorageServiceFactory;
import com.grash.mapper.FileMapper;
import com.grash.mapper.FileMapperImpl;
import com.grash.model.File;
import com.grash.model.enums.FileType;
import com.grash.repository.FileRepository;
import com.grash.utils.MultipartFileImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FileServiceThumbnailTest {

    private final FileRepository fileRepository = mock(FileRepository.class);
    private final StorageService storageService = mock(StorageService.class);
    private final StorageServiceFactory storageServiceFactory = mock(StorageServiceFactory.class);
    private final FileService fileService = new FileService(fileRepository, storageServiceFactory);
    private final FileMapper fileMapper = new FileMapperImpl();

    @BeforeEach
    void setUp() {
        when(storageServiceFactory.getStorageService()).thenReturn(storageService);
        when(storageService.generateSignedUrl(anyString(), anyLong())).thenAnswer(call -> "signed:" + call.getArgument(0));
        ReflectionTestUtils.setField(fileMapper, "storageServiceFactory", storageServiceFactory);
    }

    private static MultipartFileImpl photo() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB), "jpg", output);
        return new MultipartFileImpl(output.toByteArray(), "photo.jpg");
    }

    private static File file(String thumbnailPath) {
        File file = new File("photo.jpg", "company 1/photo.jpg", FileType.IMAGE, null, false);
        file.setThumbnailPath(thumbnailPath);
        return file;
    }

    @Test
    void theThumbnailGoesNextToTheOriginal() throws IOException {
        when(storageService.upload(any(), eq("company 1"))).thenReturn("company 1/x thumbnail.jpg");

        assertEquals("company 1/x thumbnail.jpg", fileService.uploadThumbnail(photo(), "company 1"));
    }

    @Test
    void aFailingThumbnailDoesNotFailTheUpload() throws IOException {
        when(storageService.upload(any(), any())).thenThrow(new CustomException("down", HttpStatus.UNPROCESSABLE_ENTITY));

        assertNull(fileService.uploadThumbnail(photo(), "company 1"));
        assertNull(fileService.uploadThumbnail(new MultipartFileImpl("text".getBytes(), "fake.jpg"), "company 1"));
    }

    @Test
    void deletingAFileDeletesItsThumbnailEvenIfStorageFails() {
        when(fileRepository.findById(5L)).thenReturn(Optional.of(file("company 1/x thumbnail.jpg")));
        doThrow(new CustomException("down", HttpStatus.INTERNAL_SERVER_ERROR)).when(storageService).delete(any());

        fileService.delete(5L);

        verify(fileRepository).deleteById(5L);
        verify(storageService).delete("company 1/x thumbnail.jpg");
    }

    @Test
    void thumbnailUrlFallsBackToTheFullImage() {
        FileThumbnailDTO withThumbnail = fileMapper.toThumbnailDto(file("company 1/x thumbnail.jpg"));
        assertEquals("signed:company 1/photo.jpg", withThumbnail.getUrl());
        assertEquals("signed:company 1/x thumbnail.jpg", withThumbnail.getThumbnailUrl());

        assertEquals("signed:company 1/photo.jpg", fileMapper.toThumbnailDto(file(null)).getThumbnailUrl());
    }
}
