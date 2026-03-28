package com.example.mathmatch.modules.auth.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User implements UserDetails {

    private static final long serialVersionUID = 1L; 

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @JsonIgnore
    @Column(name = "password_hash", nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "cpf", unique = true, length = 14)
    private String cpf;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "birth_date")
    private LocalDate birthDate;
    
    @Column(name = "postal_code")
    private String postalCode; 
    
    @Column(name = "address")
    private String address; 
    
    @Column(name = "address_number")
    private String addressNumber; 
    
    @Column(name = "complement")
    private String complement;    
    
    @Column(name = "province")
    private String province;
    
    @CreationTimestamp
    private LocalDateTime createdAt;
    
    @Builder.Default
    @Column(name = "is_email_verified")
    private boolean isEmailVerified = false;
    
    @Builder.Default
    private boolean active = true;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + this.role.name()));
    }

    @Override
    public String getUsername() {
        return this.email;
    }

	@Override 
    public boolean isAccountNonExpired() { 
    	return true; 
    }
    @Override 
    public boolean isAccountNonLocked() { 
    	return true; 
    }
    @Override 
    public boolean isCredentialsNonExpired() { 
    	return true; 
    }
    @Override 
    public boolean isEnabled() { 
    	return active; 
    }
}