package com.solar.backend.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Push notification token of a phone running the mobile app. */
@Entity
@Table(name = "device_tokens")
@Data
@NoArgsConstructor
public class DeviceToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 512)
    private String token;

    // ANDROID or IOS
    private String platform;

    @Column(nullable = false)
    private String username;

    private LocalDateTime createdAt;
}
