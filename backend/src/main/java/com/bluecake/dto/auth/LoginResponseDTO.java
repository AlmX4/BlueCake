package com.bluecake.dto.auth;

import com.bluecake.dto.user.UserResponseDTO;

/**
 * Response payload returned after successful authentication (MOD-01, POST /api/auth/login).
 */
public class LoginResponseDTO {

    private String token;
    private UserResponseDTO user;

    public LoginResponseDTO() {
    }

    public LoginResponseDTO(String token, UserResponseDTO user) {
        this.token = token;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public UserResponseDTO getUser() {
        return user;
    }

    public void setUser(UserResponseDTO user) {
        this.user = user;
    }
}
