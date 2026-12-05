package com.photogallery.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name = "albums")
public class Album {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id") private User owner;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "parent_album_id") private Album parent;
    @Column(nullable = false, length = 150) private String title;
    @Column(columnDefinition = "text") private String description;
    @Column(nullable = false) private boolean privacy;
    @Column(name = "is_master", nullable = false) private boolean master;
    @Column(name = "deleted_at") private LocalDateTime deletedAt;
    @Column(name = "effective_deleted", nullable = false) private boolean effectiveDeleted;
    public Long getId() { return id; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public Album getParent() { return parent; }
    public void setParent(Album parent) { this.parent = parent; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isPrivacy() { return privacy; }
    public void setPrivacy(boolean privacy) { this.privacy = privacy; }
    public boolean isMaster() { return master; }
    public void setMaster(boolean master) { this.master = master; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public boolean isEffectiveDeleted() { return effectiveDeleted; }
    public void setEffectiveDeleted(boolean effectiveDeleted) { this.effectiveDeleted = effectiveDeleted; }
}
