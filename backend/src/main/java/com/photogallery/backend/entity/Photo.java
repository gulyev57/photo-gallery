package com.photogallery.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="photos")
public class Photo {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="album_id") private Album album;
    @Column(nullable=false, length=150) private String title;
    @Column(columnDefinition="text") private String description;
    @Column(length=255) private String location;
    @Column(name="cloudinary_public_id", nullable=false, length=255) private String publicId;
    @Column(name="category_id") private Long categoryId;
    @Column(name="deleted_at") private LocalDateTime deletedAt;
    @Column(name="moderation_hidden", nullable=false) private boolean moderationHidden;
    public Long getId(){return id;} public Album getAlbum(){return album;} public void setAlbum(Album value){album=value;}
    public String getTitle(){return title;} public void setTitle(String value){title=value;}
    public String getDescription(){return description;} public void setDescription(String value){description=value;}
    public String getLocation(){return location;} public void setLocation(String value){location=value;}
    public String getPublicId(){return publicId;} public void setPublicId(String value){publicId=value;}
    public Long getCategoryId(){return categoryId;} public void setCategoryId(Long value){categoryId=value;}
    public LocalDateTime getDeletedAt(){return deletedAt;} public void setDeletedAt(LocalDateTime value){deletedAt=value;}
    public boolean isModerationHidden(){return moderationHidden;} public void setModerationHidden(boolean value){moderationHidden=value;}
}
