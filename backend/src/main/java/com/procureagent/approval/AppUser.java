package com.procureagent.approval;

import com.procureagent.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "app_user")
public class AppUser extends BaseEntity {
    public String name;
    public String email;
    /** REQUESTER, MANAGER or FINANCE. */
    public String role;
    @Column(name = "manager_id")
    public Long managerId;
    @Column(name = "cost_center")
    public String costCenter;
}
