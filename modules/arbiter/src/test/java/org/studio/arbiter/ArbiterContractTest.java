package org.studio.arbiter;

import org.studio.commons.types.CommonTypes.Identifier;
import org.studio.commons.types.CommonTypes.SchemaVersion;

import java.time.Instant;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

import static org.studio.arbiter.Arbiter.*;

public final class ArbiterContractTest {
    private static final Instant NOW = Instant.parse("2026-12-28T00:00:00Z");
    private static final Identifier POLICY = new Identifier("policy", "studio-read-v1");
    private static final Identifier PRINCIPAL = new Identifier("principal", "curator");
    private static final Identifier ACTION = new Identifier("action", "record.read");
    private static final Identifier RESOURCE = new Identifier("resource", "work.001");
    private static final Identifier RESOURCE_TYPE = new Identifier("type", "artwork");
    private static final Identifier REQUEST = new Identifier("request", "req.001");

    public static void main(String[] args) {
        exactAllow();
        defaultDeny();
        explicitDenyOverridesAllow();
        resourceAndScopeSubstitutionDenied();
        expiredAndFutureRequestsDenied();
        policyValidityEnforced();
        wildcardScopeRejected();
        duplicateRulesRejected();
        policyFingerprintStableAndSensitiveToChange();
        untrustedPolicyAndPrincipalFailClosed();
        replayedRequestsDenied();
        System.out.println("arbiter contract tests: PASS");
    }

    private static void exactAllow() {
        Decision result = evaluate(request("catalogue.read", NOW.plusSeconds(60)),
                policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read"))), NOW);
        check(result.allowed() && result.reason() == Reason.EXPLICIT_ALLOW, "exact matching allow");
    }

    private static void defaultDeny() {
        Decision result = evaluate(request("catalogue.read", NOW.plusSeconds(60)),
                policy(List.of()), NOW);
        check(!result.allowed() && result.reason() == Reason.NO_MATCHING_RULE, "no rule means deny");
    }

    private static void explicitDenyOverridesAllow() {
        Rule allow = rule(Effect.ALLOW, RESOURCE, "catalogue.read");
        Rule deny = rule(Effect.DENY, RESOURCE, "catalogue.read");
        Decision result = evaluate(request("catalogue.read", NOW.plusSeconds(60)),
                policy(List.of(allow, deny)), NOW);
        check(!result.allowed() && result.reason() == Reason.EXPLICIT_DENY, "deny overrides allow");
    }

    private static void resourceAndScopeSubstitutionDenied() {
        Policy policy = policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        AuthorizationRequest otherResource = new AuthorizationRequest(REQUEST, PRINCIPAL, PrincipalType.HUMAN,
                ACTION, new Identifier("resource", "work.002"), RESOURCE_TYPE, "catalogue.read",
                NOW.minusSeconds(1), NOW.plusSeconds(60));
        check(!evaluate(otherResource, policy, NOW).allowed(), "different resource denied");
        check(!evaluate(request("catalogue.write", NOW.plusSeconds(60)), policy, NOW).allowed(),
                "different scope denied");
    }

    private static void expiredAndFutureRequestsDenied() {
        check(evaluate(request("catalogue.read", NOW), policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read"))), NOW)
                .reason() == Reason.REQUEST_EXPIRED, "expired request denied");
        AuthorizationRequest future = new AuthorizationRequest(REQUEST, PRINCIPAL, PrincipalType.HUMAN,
                ACTION, RESOURCE, RESOURCE_TYPE, "catalogue.read", NOW.plusSeconds(60), NOW.plusSeconds(120));
        check(evaluate(future, policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read"))), NOW)
                .reason() == Reason.REQUEST_FROM_FUTURE, "future request denied");
    }

    private static void policyValidityEnforced() {
        Policy expired = new Policy(POLICY, new SchemaVersion(1,0,0), NOW.minusSeconds(120),
                NOW.minusSeconds(1), List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        check(!evaluate(request("catalogue.read", NOW.plusSeconds(60)), expired, NOW).allowed(), "expired policy denied");
        Policy future = new Policy(POLICY, new SchemaVersion(1,0,0), NOW.plusSeconds(10),
                NOW.plusSeconds(120), List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        check(evaluate(request("catalogue.read", NOW.plusSeconds(60)), future, NOW).reason()
                == Reason.POLICY_NOT_YET_VALID, "not-yet-valid policy denied");
    }

    private static void wildcardScopeRejected() {
        try { rule(Effect.ALLOW, RESOURCE, "*"); throw new AssertionError("wildcard scope accepted"); }
        catch (IllegalArgumentException expected) { }
    }

    private static void duplicateRulesRejected() {
        Rule duplicate = rule(Effect.ALLOW, RESOURCE, "catalogue.read");
        try { policy(List.of(duplicate, duplicate)); throw new AssertionError("duplicate rule accepted"); }
        catch (IllegalArgumentException expected) { }
    }

    private static void policyFingerprintStableAndSensitiveToChange() {
        Policy first = policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        Policy same = policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        Policy changed = policy(List.of(rule(Effect.DENY, RESOURCE, "catalogue.read")));
        check(first.fingerprint().equals(same.fingerprint()), "same policy has stable fingerprint");
        check(!first.fingerprint().equals(changed.fingerprint()), "changed policy has different fingerprint");
    }

    private static void untrustedPolicyAndPrincipalFailClosed() {
        AuthorizationRequest request = request("catalogue.read", NOW.plusSeconds(60));
        Policy policy = policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        Decision untrustedPolicy = Arbiter.evaluate(request, policy, NOW, candidate -> false, (id, type) -> true, new InMemoryReplayGuard());
        check(!untrustedPolicy.allowed() && untrustedPolicy.reason() == Reason.POLICY_UNVERIFIED,
                "untrusted policy fails closed");
        Decision unverifiedPrincipal = Arbiter.evaluate(request, policy, NOW, candidate -> true, (id, type) -> false, new InMemoryReplayGuard());
        check(!unverifiedPrincipal.allowed() && unverifiedPrincipal.reason() == Reason.PRINCIPAL_UNVERIFIED,
                "unverified principal fails closed");
        Decision verifierCrash = Arbiter.evaluate(request, policy, NOW,
                candidate -> { throw new IllegalStateException("verifier unavailable"); }, (id, type) -> true, new InMemoryReplayGuard());
        check(!verifierCrash.allowed() && verifierCrash.reason() == Reason.POLICY_UNVERIFIED,
                "verifier failure fails closed");
    }

    private static void replayedRequestsDenied() {
        AuthorizationRequest request = request("catalogue.read", NOW.plusSeconds(60));
        Policy policy = policy(List.of(rule(Effect.ALLOW, RESOURCE, "catalogue.read")));
        InMemoryReplayGuard guard = new InMemoryReplayGuard();
        Decision first = Arbiter.evaluate(request, policy, NOW, candidate -> true,
                (id, type) -> true, guard);
        Decision replay = Arbiter.evaluate(request, policy, NOW, candidate -> true,
                (id, type) -> true, guard);
        check(first.allowed(), "first request may be allowed");
        check(!replay.allowed() && replay.reason() == Reason.REQUEST_REPLAYED,
                "duplicate request ID is denied");
        Decision unavailable = Arbiter.evaluate(request("catalogue.read", NOW.plusSeconds(60)), policy, NOW,
                candidate -> true, (id, type) -> true, (id, expiry) -> {
                    throw new IllegalStateException("replay store unavailable");
                });
        check(!unavailable.allowed() && unavailable.reason() == Reason.REPLAY_GUARD_UNAVAILABLE,
                "replay guard failure denies");
    }

    private static final class InMemoryReplayGuard implements RequestReplayGuard {
        private final Set<Identifier> claimed = new HashSet<>();
        @Override public boolean claimOnce(Identifier requestId, Instant expiresAt) {
            return claimed.add(requestId);
        }
    }

    private static Decision evaluate(AuthorizationRequest request, Policy policy, Instant now) {
        return Arbiter.evaluate(request, policy, now, candidate -> true, (id, type) -> true, new InMemoryReplayGuard());
    }

    private static AuthorizationRequest request(String scope, Instant expires) {
        return new AuthorizationRequest(REQUEST, PRINCIPAL, PrincipalType.HUMAN, ACTION,
                RESOURCE, RESOURCE_TYPE, scope, NOW.minusSeconds(1), expires);
    }
    private static Rule rule(Effect effect, Identifier resource, String scope) {
        return new Rule(PRINCIPAL, PrincipalType.HUMAN, ACTION, resource, RESOURCE_TYPE, scope, effect);
    }
    private static Policy policy(List<Rule> rules) {
        return new Policy(POLICY, new SchemaVersion(1,0,0), NOW.minusSeconds(60), NOW.plusSeconds(600), rules);
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
