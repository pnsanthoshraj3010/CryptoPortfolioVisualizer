package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.request.LoginRequest;
import com.cryptoviz.portfolio.dto.request.RegisterRequest;
import com.cryptoviz.portfolio.dto.response.UserResponse;
import com.cryptoviz.portfolio.entity.User;
import com.cryptoviz.portfolio.exception.DuplicateResourceException;
import com.cryptoviz.portfolio.repository.UserRepository;
import com.cryptoviz.portfolio.security.SecurityUtils;
import com.cryptoviz.portfolio.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
    }

    @Transactional
    public UserResponse register(
            RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        String username = request.username().trim();
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new DuplicateResourceException("Username is already taken");
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email address is already registered");
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDefaultCurrency("INR");
        User saved = userRepository.save(user);

        authenticateSession(username, request.password(), httpRequest, httpResponse);
        return toUserResponse(saved);
    }

    public UserResponse login(
            LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        Authentication authentication = authenticateSession(
                request.usernameOrEmail().trim(),
                request.password(),
                httpRequest,
                httpResponse
        );
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        return new UserResponse(
                principal.getId(),
                principal.getUsername(),
                principal.getUsername(),
                principal.getEmail(),
                principal.getDefaultCurrency()
        );
    }

    public void logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    public UserResponse getCurrentUser() {
        UserPrincipal principal = SecurityUtils.getCurrentUserPrincipal();
        return new UserResponse(
                principal.getId(),
                principal.getUsername(),
                principal.getUsername(),
                principal.getEmail(),
                principal.getDefaultCurrency()
        );
    }

    private Authentication authenticateSession(
            String usernameOrEmail,
            String rawPassword,
            HttpServletRequest request,
            HttpServletResponse response) {

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(usernameOrEmail, rawPassword)
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        return authentication;
    }

    private UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getUsername(),
                user.getEmail(),
                user.getDefaultCurrency()
        );
    }
}
