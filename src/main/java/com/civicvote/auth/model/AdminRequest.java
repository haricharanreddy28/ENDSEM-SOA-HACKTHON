package com.civicvote.auth.model;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/** Body of POST /auth/admins (an administrator creates another administrator). */
public class AdminRequest {

    @NotBlank(message = "adminId is required")
    @Size(max = 128, message = "adminId must be at most 128 characters")
    @Pattern(regexp = "[A-Za-z0-9._@-]+", message = "adminId may only contain letters, digits and . _ @ -")
    private String adminId;

    @NotBlank(message = "password is required")
    @Size(min = 12, max = 1024, message = "password must be at least 12 characters")
    private String password;

    public AdminRequest() {
    }

    public AdminRequest(String adminId, String password) {
        this.adminId = adminId;
        this.password = password;
    }

    public String getAdminId() {
        return adminId;
    }

    public void setAdminId(String adminId) {
        this.adminId = adminId;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    @Override
    public String toString() {
        return "AdminRequest{adminId='[PROTECTED]', password='[PROTECTED]'}";
    }
}
