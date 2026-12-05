package com.photogallery.backend.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.photogallery.backend.repository.AlbumRepository;
import com.photogallery.backend.repository.PhotoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionTemplate;

class PhotoServiceTest {
    @Test void compensatesCloudinaryWhenDatabaseTransactionFails() throws Exception {
        PhotoRepository photos=mock(PhotoRepository.class);
        AlbumRepository albums=mock(AlbumRepository.class);
        JdbcTemplate jdbc=mock(JdbcTemplate.class);
        CloudinaryService cloud=mock(CloudinaryService.class);
        TransactionTemplate transactions=mock(TransactionTemplate.class);
        MockMultipartFile file=new MockMultipartFile("file","a.jpg","image/jpeg",new byte[]{(byte)0xff,(byte)0xd8,(byte)0xff,1});
        when(cloud.upload(file)).thenReturn("restricted/test");
        when(transactions.execute(any())).thenThrow(new IllegalStateException("database failed"));
        PhotoService service=new PhotoService(photos,albums,jdbc,cloud,transactions);
        assertThrows(IllegalStateException.class, () -> service.create("owner",new PhotoService.Input("Title",null,null,1L,null,null),file));
        verify(cloud).delete("restricted/test");
    }
}
