
package com.cloudrecommendation.auth.dto;

public class AuthResponse {

    private String token;
    private String tokenType;
    private Long id;
    private String name;
    private String email;

    public AuthResponse() {
    }

    public AuthResponse(
            String token,
            Long id,
            String name,
            String email) {

        this.token = token;
        this.tokenType = "Bearer";
        this.id = id;
        this.name = name;
        this.email = email;
    }

    public String getToken() {
        return token;
    }

    public String getTokenType() {
        return tokenType;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }
}
