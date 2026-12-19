package com.safesphere.common.tenant;

import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.auth.Role;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.hibernate.Session;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Automatically enables the Hibernate tenantFilter on every repository call
 * whenever a non-platform-admin request has a tenant_id in {@link TenantContext}.
 */
@Aspect
@Component
public class TenantFilterAspect {

    @PersistenceContext
    private EntityManager entityManager;

    @Before("execution(* com.safesphere..*Repository.*(..))")
    public void enableTenantFilter() {
        UUID tenantId = TenantContext.getTenantId();
        if (tenantId == null || entityManager == null) {
            return;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user
                && (user.role() == Role.PLATFORM_ADMIN || user.role() == Role.PLATFORM_SUPPORT)) {
            return;
        }
        Session session = entityManager.unwrap(Session.class);
        if (session != null && session.isOpen()) {
            session.enableFilter(TenantEntity.TENANT_FILTER)
                    .setParameter("tenantId", tenantId);
        }
    }
}
