package cl.rutaexpress.envios.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@EnableCaching
public class ConfiguracionCache {

    public static final String CACHE_SERVICIOS = "catalogoServicios";
    public static final String CACHE_SUCURSALES = "catalogoSucursales";
    public static final String CACHE_GEOGRAFIA = "catalogoGeografico";

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager(CACHE_SERVICIOS, CACHE_SUCURSALES);
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(500)
                .expireAfterWrite(Duration.ofMinutes(10)));
        manager.registerCustomCache(CACHE_GEOGRAFIA, Caffeine.newBuilder()
                .maximumSize(1)
                .expireAfterWrite(Duration.ofHours(12))
                .build());
        return manager;
    }
}
