package com.ainnovaq.metrado.identity.security;

import java.time.Instant;
import java.util.Optional;

import com.ainnovaq.metrado.identity.domain.User;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

@Component
public class TokenService {

	static final String ISSUER = "ainnovaq-metrado";

	static final String TYPE_CLAIM = "typ";

	static final String ACCESS = "access";

	static final String REFRESH = "refresh";

	static final String ROLE_CLAIM = "role";

	static final String SESSION_CLAIM = "ver";

	public record RefreshSession(Long userId, int sessionVersion) {
	}

	private final JwtEncoder encoder;

	private final JwtDecoder refreshDecoder;

	private final SecurityProperties properties;

	public TokenService(JwtEncoder encoder, @Qualifier("refreshTokenDecoder") JwtDecoder refreshDecoder,
			SecurityProperties properties) {
		this.encoder = encoder;
		this.refreshDecoder = refreshDecoder;
		this.properties = properties;
	}

	public String accessToken(User user) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(now.plus(properties.accessTokenTtl()))
			.claim(TYPE_CLAIM, ACCESS)
			.claim(ROLE_CLAIM, user.getRole().name())
			.claim(SESSION_CLAIM, user.getSessionVersion())
			.build();
		return encode(claims);
	}

	public String refreshToken(User user) {
		Instant now = Instant.now();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(now.plus(properties.refreshTokenTtl()))
			.claim(TYPE_CLAIM, REFRESH)
			.claim(SESSION_CLAIM, user.getSessionVersion())
			.build();
		return encode(claims);
	}

	public Optional<RefreshSession> refreshSession(String token) {
		if (token == null || token.isBlank()) {
			return Optional.empty();
		}
		try {
			Jwt jwt = refreshDecoder.decode(token);
			Object version = jwt.getClaim(SESSION_CLAIM);
			return Optional.of(new RefreshSession(Long.valueOf(jwt.getSubject()),
					version instanceof Number n ? n.intValue() : 0));
		}
		catch (JwtException | NumberFormatException ex) {
			return Optional.empty();
		}
	}

	private String encode(JwtClaimsSet claims) {
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
