package org.example.service;

import org.example.util.AppConfig;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.io.InputStream;
import java.net.URI;
import java.nio.file.Path;

/** Pristup objektima u konfigurisanom Cloudflare R2 bucketu. */
public final class FileStorageService implements AutoCloseable {
    private final String bucket;
    private final S3Client client;

    public FileStorageService() {
        bucket = required("r2.bucket");
        var credentials = AwsBasicCredentials.create(required("r2.access-key"), required("r2.secret-key"));
        client = S3Client.builder()
                .endpointOverride(URI.create(required("r2.endpoint")))
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(credentials))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false)
                        .build())
                .build();
    }

    private static String required(String name) {
        String value = AppConfig.get(name);
        if (value == null) {
            throw new IllegalStateException("Nedostaje R2 postavka " + name);
        }
        return value;
    }

    public void upload(String key, Path source, String contentType) {
        client.putObject(request -> request.bucket(bucket).key(key).contentType(contentType),
                RequestBody.fromFile(source));
    }

    /** Pozivalac zatvara vraćeni tok nakon čitanja. */
    public InputStream download(String key) {
        return client.getObject(request -> request.bucket(bucket).key(key));
    }

    public void delete(String key) {
        client.deleteObject(request -> request.bucket(bucket).key(key));
    }

    @Override
    public void close() {
        client.close();
    }
}
