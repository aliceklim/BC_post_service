package faang.school.postservice.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MinioConfig {
    @Bean
    public MinioClient minioClient(@Value("${minio.endpoint}") String endpoint, @Value("${minio.user}") String user,
                                   @Value("${minio.password}") String password) {
        MinioClient client = MinioClient.builder().endpoint(endpoint).credentials(user, password).build();
        // The default is 5 minutes, which is too long to keep someone waiting
        client.setTimeout(5_000, 10_000, 10_000);
        return client;
    }
}
