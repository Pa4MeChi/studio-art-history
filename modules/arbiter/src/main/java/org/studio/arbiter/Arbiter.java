package org.studio.arbiter;

import org.studio.commons.types.CommonTypes.ContentDigest;
import org.studio.commons.types.CommonTypes.Identifier;
import org.studio.commons.types.CommonTypes.SchemaVersion;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic, exact-match authorization evaluator.
 *
 * It returns a decision only. It does not execute operations, issue bearer
 * capabilities, authenticate principals, persist policy, or enforce at a resource.
 */
public final class Arbiter {
    private Arbiter() {}

    public static final Duration MAX_REQUEST_LIFETIME = Duration.ofMinutes(5);
    public static final Duration MAX_FUTURE_CLOCK_SKEW = Duration.ofSeconds(30);
    public static final int MAX_POLICY_RULES = 10_000;

    public enum PrincipalType { HUMAN, MODULE, SERVICE }
    public enum Effect { ALLOW, DENY }
    public enum Reason {
        EXPLICIT_DENY, EXPLICIT_ALLOW, NO_MATCHING_RULE, POLICY_NOT_YET_VALID,
        POLICY_EXPIRED, REQUEST_EXPIRED, REQUEST_FROM_FUTURE, POLICY_UNVERIFIED, PRINCIPAL_UNVERIFIED, REQUEST_REPLAYED, REPLAY_GUARD_UNAVAILABLE
    }

    public record AuthorizationRequest(Identifier requestId, Identifier principalId,
                                       PrincipalType principalType, Identifier actionId,
                                       Identifier resourceId, Identifier resourceType,
                                       String scope, Instant issuedAt, Instant expiresAt) {
        public AuthorizationRequest {
            Objects.requireNonNull(requestId); Objects.requireNonNull(principalId);
            Objects.requireNonNull(principalType); Objects.requireNonNull(actionId);
            Objects.requireNonNull(resourceId); Objects.requireNonNull(resourceType);
            scope = boundedScope(scope);
            Objects.requireNonNull(issuedAt); Objects.requireNonNull(expiresAt);
            if (!expiresAt.isAfter(issuedAt)) throw new IllegalArgumentException("Request expiry must follow issue time");
            if (Duration.between(issuedAt, expiresAt).compareTo(MAX_REQUEST_LIFETIME) > 0)
                throw new IllegalArgumentException("Request lifetime exceeds five-minute bound");
        }
    }

    /** Exact-match rule. No wildcard or implicit inheritance is supported. */
    public record Rule(Identifier principalId, PrincipalType principalType,
                       Identifier actionId, Identifier resourceId, Identifier resourceType,
                       String scope, Effect effect) {
        public Rule {
            Objects.requireNonNull(principalId); Objects.requireNonNull(principalType);
            Objects.requireNonNull(actionId); Objects.requireNonNull(resourceId);
            Objects.requireNonNull(resourceType); scope = boundedScope(scope);
            Objects.requireNonNull(effect);
        }
        boolean matches(AuthorizationRequest request) {
            return principalId.equals(request.principalId())
                    && principalType == request.principalType()
                    && actionId.equals(request.actionId())
                    && resourceId.equals(request.resourceId())
                    && resourceType.equals(request.resourceType())
                    && scope.equals(request.scope());
        }
    }

    public record Policy(Identifier policyId, SchemaVersion version,
                         Instant validFrom, Instant validUntil, List<Rule> rules) {
        public Policy {
            Objects.requireNonNull(policyId); Objects.requireNonNull(version);
            Objects.requireNonNull(validFrom); Objects.requireNonNull(validUntil);
            rules = List.copyOf(Objects.requireNonNull(rules));
            if (!validUntil.isAfter(validFrom)) throw new IllegalArgumentException("Policy validity interval is empty");
            if (rules.size() > MAX_POLICY_RULES) throw new IllegalArgumentException("Policy rule limit exceeded");
            Set<Rule> unique = new HashSet<>();
            for (Rule rule : rules) {
                Objects.requireNonNull(rule, "rule");
                if (!unique.add(rule)) throw new IllegalArgumentException("Duplicate policy rule");
            }
        }

        /** Unkeyed policy fingerprint for change detection, not policy authentication. */
        public ContentDigest fingerprint() {
            StringBuilder canonical = new StringBuilder();
            canonical.append(policyId).append('\n').append(version).append('\n')
                    .append(validFrom).append('\n').append(validUntil).append('\n');
            rules.stream()
                    .sorted((a, b) -> canonicalRule(a).compareTo(canonicalRule(b)))
                    .forEach(rule -> canonical.append(canonicalRule(rule)).append('\n'));
            return ContentDigest.sha256(canonical.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Trusted composition-root adapters must authenticate policy provenance/signature and principal identity. */
    @FunctionalInterface
    public interface PolicyVerifier {
        boolean isTrusted(Policy policy);
    }

    @FunctionalInterface
    public interface PrincipalVerifier {
        boolean isAuthenticated(Identifier principalId, PrincipalType principalType);
    }

    /** Must atomically claim a request ID and retain it until expiry; persistent adapters are required in production. */
    @FunctionalInterface
    public interface RequestReplayGuard {
        boolean claimOnce(Identifier requestId, Instant expiresAt);
    }

    public record Decision(Identifier requestId, Identifier policyId, SchemaVersion policyVersion,
                           Instant evaluatedAt, boolean allowed, Reason reason,
                           ContentDigest policyFingerprint) {
        public Decision {
            Objects.requireNonNull(requestId); Objects.requireNonNull(policyId);
            Objects.requireNonNull(policyVersion); Objects.requireNonNull(evaluatedAt);
            Objects.requireNonNull(reason); Objects.requireNonNull(policyFingerprint);
        }
    }

    public static Decision evaluate(AuthorizationRequest request, Policy policy, Instant now,
                                    PolicyVerifier policyVerifier, PrincipalVerifier principalVerifier,
                                    RequestReplayGuard replayGuard) {
        Objects.requireNonNull(request); Objects.requireNonNull(policy); Objects.requireNonNull(now);
        Objects.requireNonNull(policyVerifier); Objects.requireNonNull(principalVerifier);
        Objects.requireNonNull(replayGuard);
        ContentDigest fingerprint = policy.fingerprint();
        boolean trustedPolicy;
        try { trustedPolicy = policyVerifier.isTrusted(policy); }
        catch (RuntimeException verifierFailure) { trustedPolicy = false; }
        if (!trustedPolicy)
            return decision(request, policy, now, false, Reason.POLICY_UNVERIFIED, fingerprint);
        boolean authenticatedPrincipal;
        try { authenticatedPrincipal = principalVerifier.isAuthenticated(request.principalId(), request.principalType()); }
        catch (RuntimeException verifierFailure) { authenticatedPrincipal = false; }
        if (!authenticatedPrincipal)
            return decision(request, policy, now, false, Reason.PRINCIPAL_UNVERIFIED, fingerprint);
        if (now.isBefore(policy.validFrom()))
            return decision(request, policy, now, false, Reason.POLICY_NOT_YET_VALID, fingerprint);
        if (!now.isBefore(policy.validUntil()))
            return decision(request, policy, now, false, Reason.POLICY_EXPIRED, fingerprint);
        if (now.isBefore(request.issuedAt().minus(MAX_FUTURE_CLOCK_SKEW)))
            return decision(request, policy, now, false, Reason.REQUEST_FROM_FUTURE, fingerprint);
        if (!now.isBefore(request.expiresAt()))
            return decision(request, policy, now, false, Reason.REQUEST_EXPIRED, fingerprint);
        boolean firstUse;
        try { firstUse = replayGuard.claimOnce(request.requestId(), request.expiresAt()); }
        catch (RuntimeException guardFailure) { firstUse = false; 
            return decision(request, policy, now, false, Reason.REPLAY_GUARD_UNAVAILABLE, fingerprint);
        }
        if (!firstUse)
            return decision(request, policy, now, false, Reason.REQUEST_REPLAYED, fingerprint);

        boolean matchedAllow = false;
        for (Rule rule : policy.rules()) {
            if (!rule.matches(request)) continue;
            if (rule.effect() == Effect.DENY)
                return decision(request, policy, now, false, Reason.EXPLICIT_DENY, fingerprint);
            matchedAllow = true;
        }
        return decision(request, policy, now, matchedAllow,
                matchedAllow ? Reason.EXPLICIT_ALLOW : Reason.NO_MATCHING_RULE, fingerprint);
    }

    private static Decision decision(AuthorizationRequest request, Policy policy, Instant now,
                                     boolean allowed, Reason reason, ContentDigest fingerprint) {
        return new Decision(request.requestId(), policy.policyId(), policy.version(), now,
                allowed, reason, fingerprint);
    }

    private static String boundedScope(String scope) {
        Objects.requireNonNull(scope, "scope");
        if (scope.length() > 128 || !scope.matches("[a-z][a-z0-9]*([.][a-z][a-z0-9_-]{0,31}){0,7}"))
            throw new IllegalArgumentException("Scope must be a bounded dotted exact value without wildcards");
        return scope;
    }

    private static String canonicalRule(Rule rule) {
        return rule.principalId() + "|" + rule.principalType() + "|" + rule.actionId()
                + "|" + rule.resourceId() + "|" + rule.resourceType() + "|"
                + rule.scope() + "|" + rule.effect();
    }
}
