package itmo.is.lab3.storage;

import io.minio.*;

import javax.annotation.PostConstruct;
import javax.enterprise.context.ApplicationScoped;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.logging.Logger;

@ApplicationScoped
public class MinioStorageService {

    private static final Logger LOG = Logger.getLogger(MinioStorageService.class.getName());

    private MinioClient client;
    private String bucket;

    @PostConstruct
    public void init() {
        String endpoint = envOrDefault("MINIO_ENDPOINT", "http://localhost:19450");
        String accessKey = envOrDefault("MINIO_ACCESS_KEY", "minioadmin");
        String secretKey = envOrDefault("MINIO_SECRET_KEY", "minioadmin");
        this.bucket = envOrDefault("MINIO_BUCKET", "imports");

        this.client = MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
    }

    public void ensureBucket() throws Exception {
        boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!exists) {
            client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
    }

    public String uploadStaging(String txId, String safeFileName, byte[] content, String contentType) throws Exception {
        ensureBucket();
        String stagingKey = "tmp/" + txId + "-" + safeFileName;
        client.putObject(PutObjectArgs.builder()
                .bucket(bucket)
                .object(stagingKey)
                .stream(new ByteArrayInputStream(content), content.length, -1)
                .contentType(contentType != null ? contentType : "application/json")
                .build());
        return stagingKey;
    }

    public void commitFile(String stagingKey, String finalKey) throws Exception {
        client.copyObject(CopyObjectArgs.builder()
                .bucket(bucket)
                .object(finalKey)
                .source(CopySource.builder().bucket(bucket).object(stagingKey).build())
                .build());
        client.removeObject(RemoveObjectArgs.builder()
                .bucket(bucket)
                .object(stagingKey)
                .build());
    }

    public void deleteQuietly(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return;
        try {
            client.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception e) {
            LOG.warning("Не удалось удалить объект из MinIO (" + objectKey + "): " + e.getMessage());
        }
    }

    public byte[] download(String objectKey) throws Exception {
        try (InputStream is = client.getObject(GetObjectArgs.builder()
                .bucket(bucket)
                .object(objectKey)
                .build())) {
            return is.readAllBytes();
        }
    }

    private static String envOrDefault(String key, String def) {
        String v = System.getenv(key);
        return (v != null && !v.isBlank()) ? v : def;
    }
}