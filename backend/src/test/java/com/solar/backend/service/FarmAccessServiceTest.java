package com.solar.backend.service;

import com.solar.backend.model.Farm;
import com.solar.backend.model.UserAccount;
import com.solar.backend.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FarmAccessServiceTest {

    private UserRepository users;
    private FarmAccessService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        service = new FarmAccessService(users);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login(String name, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                name, "x", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private Farm farm(long id) {
        Farm f = new Farm();
        f.setId(id);
        return f;
    }

    @Test
    void adminSeesEverything() {
        login("root", "ADMIN");
        assertTrue(service.isAdmin());
        assertNull(service.getAccessibleFarmIds());
        assertTrue(service.hasAccess(99L));
    }

    @Test
    void operatorOnlySeesAssignedFarms() {
        login("op", "OPERATOR");
        UserAccount u = new UserAccount();
        u.setFarms(Set.of(farm(1), farm(2)));
        when(users.findByUsername("op")).thenReturn(u);

        assertEquals(Set.of(1L, 2L), service.getAccessibleFarmIds());
        assertTrue(service.hasAccess(1L));
        assertFalse(service.hasAccess(3L));
        assertThrows(AccessDeniedException.class, () -> service.requireAccess(3L));
        assertDoesNotThrow(() -> service.requireAccess(2L));
    }

    @Test
    void nullFarmIdIsAlwaysAllowed() {
        login("op", "OPERATOR");
        assertTrue(service.hasAccess(null));
    }

    @Test
    void unknownOrAnonymousUserHasNoFarms() {
        assertEquals(Set.of(), service.getAccessibleFarmIds());
        login("ghost", "VIEWER");
        when(users.findByUsername("ghost")).thenReturn(null);
        assertEquals(Set.of(), service.getAccessibleFarmIds());
        assertFalse(service.hasAccess(1L));
    }
}
