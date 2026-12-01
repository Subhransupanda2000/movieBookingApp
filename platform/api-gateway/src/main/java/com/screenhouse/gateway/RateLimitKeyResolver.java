package com.screenhouse.gateway;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Principal;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component("rateLimitKeyResolver")
public class RateLimitKeyResolver implements KeyResolver {
    private static final RemoteAddressResolver SOCKET_PEER_RESOLVER = new RemoteAddressResolver() {
        @Override
        public InetSocketAddress resolve(ServerWebExchange exchange) {
            return exchange.getRequest().getRemoteAddress();
        }
    };

    private final RemoteAddressResolver remoteAddressResolver;

    public RateLimitKeyResolver(@Value("${gateway.rate-limit.trusted-proxy-count:0}") int trustedProxyCount) {
        if (trustedProxyCount < 0) throw new IllegalArgumentException("trusted proxy count cannot be negative");
        this.remoteAddressResolver = trustedProxyCount == 0
                ? SOCKET_PEER_RESOLVER
                : XForwardedRemoteAddressResolver.maxTrustedIndex(trustedProxyCount);
    }

    @Override
    public Mono<String> resolve(ServerWebExchange exchange) {
        return exchange.getPrincipal()
                .filter(principal -> !(principal instanceof AnonymousAuthenticationToken))
                .map(Principal::getName)
                .filter(name -> name != null && !name.isBlank())
                .map(RateLimitKeyResolver::userKey)
                .switchIfEmpty(Mono.defer(() -> clientAddress(exchange)
                        .map(RateLimitKeyResolver::clientKey)));
    }

    private Mono<String> clientAddress(ServerWebExchange exchange) {
        InetSocketAddress address = remoteAddressResolver.resolve(exchange);
        if (address == null) return Mono.empty();
        String host = address.getAddress() == null ? address.getHostString() : address.getAddress().getHostAddress();
        return host == null || host.isBlank() ? Mono.empty() : Mono.just(host);
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    static String userKey(String name) {
        return "user:" + digest(name);
    }

    static String clientKey(String address) {
        return "ip:" + digest(address);
    }
}
