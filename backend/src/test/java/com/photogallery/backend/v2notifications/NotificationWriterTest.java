package com.photogallery.backend.v2notifications;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationWriterTest {
    @Test void neverNotifiesSelf() {
        var jdbc=mock(JdbcTemplate.class);
        new NotificationWriter(jdbc).create(2L,2L,"LIKE","PHOTO",4L);
        verifyNoInteractions(jdbc);
    }
    @Test void insertsOtherUsersEvent() {
        var jdbc=mock(JdbcTemplate.class);
        new NotificationWriter(jdbc).create(2L,3L,"FOLLOW","USER",3L);
        verify(jdbc).update(contains("INSERT INTO notifications"),eq(2L),eq(3L),eq("FOLLOW"),eq("USER"),eq(3L));
    }
}
