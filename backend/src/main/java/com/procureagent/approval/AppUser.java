package com.procureagent.approval;

import com.procureagent.common.BaseEntity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "app_user")
public class AppUser extends BaseEntity {
    public String name;
    public String email;
    /** REQUESTER, MANAGER, FINANCE or SUPPLIER. */
    public String role;
    @Column(name = "manager_id")
    public Long managerId;
    @Column(name = "cost_center")
    public String costCenter;
    /** Set for SUPPLIER users: the supplier they answer for. */
    @Column(name = "supplier_id")
    public Long supplierId;
    /** BCrypt hash. Never sent to the client. */
    @JsonIgnore
    @Column(name = "password_hash")
    public String passwordHash;
}
