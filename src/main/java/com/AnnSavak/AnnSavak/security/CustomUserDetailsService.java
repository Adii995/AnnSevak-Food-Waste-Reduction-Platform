package com.AnnSavak.AnnSavak.security;

import com.AnnSavak.AnnSavak.entity.User;
import com.AnnSavak.AnnSavak.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String email)
            throws UsernameNotFoundException {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new UsernameNotFoundException("User not found"));

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getEmail())
                .password(user.getPassword())
                .authorities("ROLE_" + user.getRole())
                .disabled(
                        user.getAccountStatus() == null
                                || !"ACTIVE".equals(user.getAccountStatus())
                                || (!"ADMIN".equals(user.getRole())
                                && !"APPROVED".equals(user.getStatus()))
                )
                .build();
    }
}