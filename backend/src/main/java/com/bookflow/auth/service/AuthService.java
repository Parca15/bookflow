package com.bookflow.auth.service;

import com.bookflow.auth.entity.User;
import com.bookflow.auth.dto.request.LoginRequest;
import com.bookflow.auth.dto.request.RegisterRequest;
import com.bookflow.auth.dto.response.AuthResponse;
import com.bookflow.auth.dto.response.UserResponse;

import java.util.List;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    List<UserResponse> findAllByCompany(Long companyId);

    UserResponse toUserResponse(User user);

    void deactivateUser(Long id);

    void deactivateUser(Long id, Long requestUserId);

    void activateUser(Long id);

    void activateUser(Long id, Long requestUserId);

    void deleteUser(Long id);

    void deleteUser(Long id, Long requestUserId);

    UserResponse linkEmployee(Long id, Long employeeId, Long requestUserId);
}
