package com.uab.backend.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    private final JwtService jwtService;
    private final UserDetailsServiceImpl userDetailsService;
    private final TokenRevocationService tokenRevocationService;

    public JwtAuthenticationFilter(JwtService jwtService,
                                   UserDetailsServiceImpl userDetailsService,
                                   TokenRevocationService tokenRevocationService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.tokenRevocationService = tokenRevocationService;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authHeader.substring(7);

        // Bozuk / imzası kurcalanmış / süresi dolmuş token buradan exception fırlatır.
        // Bunu yutup kimliksiz devam ediyoruz -- böylece SecurityConfig'teki
        // AuthenticationEntryPoint devreye girip düzgün bir 401 döner (500 değil).
        try {
            String tcNo = jwtService.extractTcNo(token);

            // Cikis yapilmis token buradan geri doner. Kontrol imza
            // dogrulamasindan SONRA yapiliyor: imzasi tutmayan bir token
            // zaten yukarida exception firlatir, dolayisiyla buraya yalnizca
            // bizim urettigimiz token'lar gelir. Once bakilsaydi, saldirgan
            // uydurdugu jti'lerle iptal listesini yoklayabilirdi.
            if (tokenRevocationService.isRevoked(jwtService.extractJti(token))) {
                log.debug("Iptal edilmis token ile istek reddedildi");
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            if (tcNo != null && SecurityContextHolder.getContext().getAuthentication() == null
                    && jwtService.isTokenValid(token, tcNo)) {

                UserDetails userDetails = userDetailsService.loadUserByUsername(tcNo);

                UsernamePasswordAuthenticationToken authToken =
                        new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        } catch (JwtException | UsernameNotFoundException ex) {
            log.debug("Geçersiz JWT ile istek reddedildi: {}", ex.getMessage());
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
