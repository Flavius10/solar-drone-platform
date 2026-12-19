package com.solar.backend.repository;

import com.solar.backend.model.DeviceToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    DeviceToken findByToken(String token);

    List<DeviceToken> findByUsernameIn(Collection<String> usernames);

    void deleteByToken(String token);
}
