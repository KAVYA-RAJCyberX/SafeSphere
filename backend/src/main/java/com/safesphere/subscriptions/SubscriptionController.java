package com.safesphere.subscriptions;

import com.safesphere.auth.AuthenticatedUser;
import com.safesphere.subscriptions.dto.CreatePlanRequest;
import com.safesphere.subscriptions.dto.CreateSubscriptionRequest;
import com.safesphere.subscriptions.dto.IssueRemoteCommandRequest;
import com.safesphere.subscriptions.dto.PlanResponse;
import com.safesphere.subscriptions.dto.PlatformTenantOverviewResponse;
import com.safesphere.subscriptions.dto.RemoteCommandResponse;
import com.safesphere.subscriptions.dto.SubscriptionResponse;
import com.safesphere.subscriptions.dto.VerifyApplyCommandRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    @GetMapping("/plans")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<List<PlanResponse>> listPlans() {
        return ResponseEntity.ok(subscriptionService.listPlans());
    }

    @PostMapping("/plans")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<PlanResponse> createPlan(
            @Valid @RequestBody CreatePlanRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.createPlan(request, actor, servletRequest.getRemoteAddr()));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'PLATFORM_SUPPORT', 'TENANT_ADMIN')")
    public ResponseEntity<List<SubscriptionResponse>> listSubscriptions(
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(subscriptionService.listSubscriptions(actor));
    }

    @PostMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<SubscriptionResponse> createSubscription(
            @Valid @RequestBody CreateSubscriptionRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.createSubscription(request, actor, servletRequest.getRemoteAddr()));
    }

    @GetMapping("/overview")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'PLATFORM_SUPPORT')")
    public ResponseEntity<List<PlatformTenantOverviewResponse>> getPlatformOverview() {
        return ResponseEntity.ok(subscriptionService.getPlatformOverview());
    }

    @PostMapping("/{subscriptionId}/commands")
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<RemoteCommandResponse> issueCommand(
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody IssueRemoteCommandRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(subscriptionService.issueCommand(subscriptionId, request, actor, servletRequest.getRemoteAddr()));
    }

    @GetMapping("/{subscriptionId}/commands")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'PLATFORM_SUPPORT', 'TENANT_ADMIN')")
    public ResponseEntity<List<RemoteCommandResponse>> listCommands(
            @PathVariable UUID subscriptionId,
            @AuthenticationPrincipal AuthenticatedUser actor
    ) {
        return ResponseEntity.ok(subscriptionService.listCommands(subscriptionId, actor));
    }

    @PostMapping("/commands/{commandId}/verify-apply")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'TENANT_ADMIN')")
    public ResponseEntity<RemoteCommandResponse> verifyAndApplyCommand(
            @PathVariable UUID commandId,
            @Valid @RequestBody VerifyApplyCommandRequest request,
            @AuthenticationPrincipal AuthenticatedUser actor,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(
                subscriptionService.verifyAndApplyCommand(commandId, request, actor, servletRequest.getRemoteAddr())
        );
    }
}
