package com.grash.model.abstracts;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.grash.model.OwnUser;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.LastModifiedBy;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

@MappedSuperclass
@JsonIgnoreProperties(
        value = {"createdBy", "updatedBy"},
        allowGetters = true
)
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public abstract class Audit extends DateAudit {

    @CreatedBy
    @Column(updatable = false)
    private Long createdBy;

    @LastModifiedBy
    private Long updatedBy;

    /** Null-safe: rows created by the system (imports, scheduled jobs) have no createdBy. */
    public boolean isCreatedBy(OwnUser user) {
        return user != null && user.getId() != null && user.getId().equals(createdBy);
    }
}

