package com.cryptoviz.portfolio.service;

import com.cryptoviz.portfolio.dto.request.RegisterRequest;
import com.cryptoviz.portfolio.dto.response.UserResponse;
import com.cryptoviz.portfolio.entity.User;
import com.cryptoviz.portfolio.exception.DuplicateResourceException;
import com.cryptoviz.portfolio.repository.UserRepository;
import com.cryptoviz.portfolio.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private SecurityContextRepository securityContextRepository;
    @Mock
    private HttpServletRequest httpRequest;
    @Mock
    private HttpServletResponse httpResponse;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        authService = new AuthService(
                userRepository,
                passwordEncoder,
                authenticationManager,
                securityContextRepository
        );
    }

    @Test
    void registerHashesPasswordWithBcryptAndDefaultsToInr() {
        when(userRepository.existsByUsernameIgnoreCase("arjun")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("arjun@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });

        User savedMockUser = new User();
        savedMockUser.setId(1L);
        savedMockUser.setUsername("arjun");
        savedMockUser.setEmail("arjun@example.com");
        savedMockUser.setPasswordHash("hashed");
        savedMockUser.setDefaultCurrency("INR");
        UserPrincipal principal = new UserPrincipal(savedMockUser);

        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));

        UserResponse res = authService.register(
                new RegisterRequest("arjun", "ARJUN@example.com", "StrongPass#2026"),
                httpRequest,
                httpResponse
        );

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());

        User persisted = captor.getValue();
        assertNotEquals("StrongPass#2026", persisted.getPasswordHash());
        assertTrue(passwordEncoder.matches("StrongPass#2026", persisted.getPasswordHash()));
        assertEquals("arjun@example.com", persisted.getEmail());
        assertEquals("INR", res.defaultCurrency());
    }

    @Test
    void registerThrowsConflictWhenEmailAlreadyExists() {
        when(userRepository.existsByUsernameIgnoreCase("arjun")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("arjun@example.com")).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () ->
                authService.register(
                        new RegisterRequest("arjun", "arjun@example.com", "StrongPass#2026"),
                        httpRequest,
                        httpResponse
                ));
        verify(userRepository, never()).save(any());
    }
}
