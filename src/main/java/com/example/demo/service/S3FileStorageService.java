package com.example.demo.service;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

@Service
public class S3FileStorageService {

    private static final String LEGACY_PREFIX = "/image/";
    // 브라우저에서 열면 스크립트가 실행될 수 있어 업로드를 막는 확장자
    private static final Set<String> SCRIPTABLE_EXTENSIONS = Set.of(
            "html", "htm", "xhtml", "xht", "shtml", "svg", "svgz", "xml", "xsl", "js", "mjs");

    private final boolean s3Enabled;
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final String bucket;
    private final String keyPrefix;
    private final Duration presignedUrlDuration;
    private final Path localStorageDir;

    public S3FileStorageService(
            ObjectProvider<S3Client> s3Client,
            ObjectProvider<S3Presigner> s3Presigner,
            @Value("${aws.s3.enabled:true}") boolean s3Enabled,
            @Value("${aws.s3.bucket:}") String bucket,
            @Value("${aws.s3.key-prefix:}") String keyPrefix,
            @Value("${aws.s3.presigned-url-duration:10m}") Duration presignedUrlDuration,
            @Value("${local.storage.dir:./local-uploads}") String localStorageDir) {
        this.s3Enabled = s3Enabled;
        this.s3Client = s3Client.getIfAvailable();
        this.s3Presigner = s3Presigner.getIfAvailable();
        this.bucket = bucket;
        this.keyPrefix = normalizePrefix(keyPrefix);
        this.presignedUrlDuration = presignedUrlDuration;
        this.localStorageDir = Paths.get(localStorageDir).toAbsolutePath().normalize();
    }

    public String upload(MultipartFile file, String... pathSegments) throws IOException {
        if (s3Enabled) requireConfiguredBucket();
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("업로드할 파일이 없습니다.");
        }
        if (isScriptableFile(file.getOriginalFilename(), file.getContentType())) {
            throw new IllegalStateException("HTML·SVG·XML·JS 파일은 업로드할 수 없습니다.");
        }

        String prefix = Arrays.stream(pathSegments)
                .map(this::sanitizeSegment)
                .filter(segment -> !segment.isEmpty())
                .collect(Collectors.joining("/"));
        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String objectKey = (prefix.isEmpty() ? "" : prefix + "/")
                + UUID.randomUUID() + "_" + originalFilename;
        String physicalKey = physicalKey(objectKey);

        if (!s3Enabled) {
            Path target = resolveLocalPath(physicalKey);
            Files.createDirectories(target.getParent());
            try (var inputStream = file.getInputStream()) {
                Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return LEGACY_PREFIX + objectKey;
        }

        PutObjectRequest.Builder request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(physicalKey);
        if (file.getContentType() != null && !file.getContentType().isBlank()) {
            request.contentType(file.getContentType());
        }

        try (var inputStream = file.getInputStream()) {
            s3Client.putObject(request.build(), RequestBody.fromInputStream(inputStream, file.getSize()));
        }
        return LEGACY_PREFIX + objectKey;
    }

    // 확장자나 전송된 형식이 스크립트를 실행할 수 있는 종류인지 확인한다.
    static boolean isScriptableFile(String filename, String contentType) {
        String name = filename == null ? "" : filename.strip().replaceFirst("[.\\s]+$", "").toLowerCase(Locale.ROOT);
        if (SCRIPTABLE_EXTENSIONS.contains(name.substring(name.lastIndexOf('.') + 1)) && name.contains(".")) return true;
        try {
            return contentType != null && !contentType.isBlank() && isScriptable(MediaType.parseMediaType(contentType));
        } catch (Exception e) {
            return false; // 해석할 수 없는 형식은 열람 때 일반 파일로 내려간다
        }
    }

    // 브라우저가 문서로 열어 스크립트를 실행할 수 있는 응답 형식인지 확인한다.
    static boolean isScriptable(MediaType type) {
        String subtype = type.getSubtype().toLowerCase(Locale.ROOT);
        return subtype.equals("html") || subtype.equals("xml") || subtype.equals("xsl") || subtype.endsWith("+xml")
                || subtype.contains("javascript") || subtype.contains("ecmascript");
    }

    // 서버에서 만든 파일(근로계약서 서명본 PDF 등)을 바이트 그대로 저장하고 저장 경로(/image/...)를 반환
    public String uploadBytes(byte[] bytes, String filename, String contentType, String... pathSegments) throws IOException {
        if (s3Enabled) requireConfiguredBucket();
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("저장할 파일 내용이 없습니다.");
        }

        String prefix = Arrays.stream(pathSegments)
                .map(this::sanitizeSegment)
                .filter(segment -> !segment.isEmpty())
                .collect(Collectors.joining("/"));
        String objectKey = (prefix.isEmpty() ? "" : prefix + "/")
                + UUID.randomUUID() + "_" + sanitizeFilename(filename);
        String physicalKey = physicalKey(objectKey);

        if (!s3Enabled) {
            Path target = resolveLocalPath(physicalKey);
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
            return LEGACY_PREFIX + objectKey;
        }

        s3Client.putObject(PutObjectRequest.builder()
                .bucket(bucket)
                .key(physicalKey)
                .contentType(contentType)
                .build(), RequestBody.fromBytes(bytes));
        return LEGACY_PREFIX + objectKey;
    }

    public URL createPresignedGetUrl(String storedPath) {
        return createPresignedGetUrl(storedPath, false);
    }

    public URL createPresignedDownloadUrl(String storedPath) {
        return createPresignedGetUrl(storedPath, true);
    }

    private URL createPresignedGetUrl(String storedPath, boolean download) {
        if (!s3Enabled) {
            throw new UnsupportedOperationException(
                    "로컬 저장 모드(aws.s3.enabled=false)에서는 presigned URL을 지원하지 않습니다. "
                            + "/image/** 또는 /download/image/** 스트리밍 엔드포인트를 사용하세요.");
        }
        requireConfiguredBucket();
        String objectKey = toObjectKey(storedPath);
        GetObjectRequest.Builder getRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(physicalKey(objectKey));
        if (download) {
            getRequest.responseContentDisposition(contentDisposition(objectFilename(objectKey), true));
        }
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(presignedUrlDuration)
                .getObjectRequest(getRequest.build())
                .build();
        return s3Presigner.presignGetObject(presignRequest).url();
    }

    /** 저장 경로에서 원본 파일을 찾아 브라우저가 API 응답으로 직접 읽을 수 있게 스트리밍한다. */
    public ResponseEntity<InputStreamResource> streamObject(String storedPath, boolean download) {
        if (storedPath == null || !storedPath.startsWith(LEGACY_PREFIX)) {
            return streamObjectKey(toObjectKey(storedPath), download);
        }
        // 파일명에 포함된 %20도 실제 키의 일부일 수 있으므로 저장 경로를 먼저 사용한다.
        String objectKey = validateObjectKey(storedPath.substring(LEGACY_PREFIX.length()).replace('\\', '/'));
        String legacyKey;
        // 이전 화면에서 이중 인코딩한 링크를 처리하기 위해 대체 키를 만든다.
        try {
            legacyKey = toObjectKey(storedPath);
        } catch (IllegalArgumentException e) {
            return streamObjectKey(objectKey, download);
        }
        if (objectKey.equals(legacyKey)) return streamObjectKey(objectKey, download);

        // 저장 경로 그대로의 키를 먼저 찾고, 없으면 디코딩한 대체 키로 다시 찾는다.
        try {
            var response = streamObjectKey(objectKey, download);
            if (response.getStatusCode().value() != 404) return response;
        } catch (S3Exception e) {
            // 버킷 목록 권한이 없으면 S3는 키가 없을 때도 403을 반환할 수 있다.
            if (e.statusCode() != 403) throw e;
            var response = streamObjectKey(legacyKey, download);
            if (response.getStatusCode().value() == 404) throw e;
            return response;
        }
        return streamObjectKey(legacyKey, download);
    }

    // HTTP 경로의 인코딩만 한 번 풀고 파일명에 실제로 포함된 % 문자를 보존한다.
    public ResponseEntity<InputStreamResource> streamRequestObject(String requestPath, boolean download) {
        return streamObject(decodePath(requestPath), download);
    }

    // 확정된 오브젝트 키로 로컬 저장소 또는 S3에서 파일을 읽어 응답 헤더와 함께 내려주는 메서드
    private ResponseEntity<InputStreamResource> streamObjectKey(String objectKey, boolean download) {
        // S3를 쓰지 않는 로컬 환경은 로컬 업로드 폴더에서 파일을 읽는다.
        if (!s3Enabled) {
            Path localPath = resolveLocalPath(physicalKey(objectKey));
            if (!Files.exists(localPath)) {
                return ResponseEntity.notFound().build();
            }
            HttpHeaders headers = new HttpHeaders();
            MediaType mediaType;
            try {
                String probed = Files.probeContentType(localPath);
                mediaType = (probed == null || probed.isBlank())
                        ? MediaType.APPLICATION_OCTET_STREAM
                        : MediaType.parseMediaType(probed);
            } catch (Exception e) {
                mediaType = MediaType.APPLICATION_OCTET_STREAM;
            }
            headers.setContentType(mediaType);
            try {
                headers.setContentLength(Files.size(localPath));
            } catch (IOException ignored) {
                // content-length는 부가 정보라 실패해도 스트리밍 자체는 계속한다.
            }
            try {
                return streamWithFilename(Files.newInputStream(localPath), objectKey, mediaType, headers, download);
            } catch (IOException e) {
                throw new IllegalStateException("로컬 파일을 읽을 수 없습니다: " + localPath, e);
            }
        }

        requireConfiguredBucket();
        GetObjectRequest getRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(physicalKey(objectKey))
                .build();

        ResponseInputStream<GetObjectResponse> s3Object;
        try {
            s3Object = s3Client.getObject(getRequest);
        } catch (NoSuchKeyException e) {
            return ResponseEntity.notFound().build();
        }
        GetObjectResponse meta = s3Object.response();

        HttpHeaders headers = new HttpHeaders();
        MediaType mediaType;
        try {
            mediaType = (meta.contentType() == null || meta.contentType().isBlank())
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(meta.contentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        headers.setContentType(mediaType);
        if (meta.contentLength() != null) {
            headers.setContentLength(meta.contentLength());
        }
        return streamWithFilename(s3Object, objectKey, mediaType, headers, download);
    }

    // 응답에 표시할 파일명을 복원하고, 형식 판별에 사용한 바이트까지 포함해 원본을 전송한다.
    private ResponseEntity<InputStreamResource> streamWithFilename(InputStream input, String objectKey,
            MediaType mediaType, HttpHeaders headers, boolean download) {
        // 형식 판별로 앞부분을 읽은 뒤 처음으로 되돌릴 수 있도록 버퍼 스트림으로 감싼다.
        BufferedInputStream content = new BufferedInputStream(input);
        try {
            String filename = DownloadFileFormat.resolveFilename(objectFilename(objectKey), mediaType, content);
            // 브라우저가 형식을 추측해 문서로 열지 못하게 하고, 스크립트가 실행될 수 있는 형식은 다운로드로만 내려준다.
            headers.set("X-Content-Type-Options", "nosniff");
            if (isScriptable(mediaType)) {
                headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
                download = true;
            }
            headers.set(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(filename, download));
            return ResponseEntity.ok().headers(headers).body(new InputStreamResource(content));
        } catch (IOException e) {
            try {
                content.close();
            } catch (IOException closeError) {
                e.addSuppressed(closeError);
            }
            throw new IllegalStateException("다운로드할 파일을 읽을 수 없습니다.", e);
        }
    }

    // 오브젝트 키의 마지막 구간을 파일명으로 쓰고, 헤더 주입을 막기 위해 줄바꿈 문자를 제거한다.
    private String objectFilename(String objectKey) {
        return objectKey.substring(objectKey.lastIndexOf('/') + 1).replace("\r", "").replace("\n", "");
    }

    // 다운로드(attachment) 또는 미리보기(inline)용 Content-Disposition 값을 한글 파일명 인코딩으로 만든다.
    private String contentDisposition(String filename, boolean download) {
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8)
                .replace("+", "%20").replace("*", "%2A");
        return (download ? "attachment" : "inline") + "; filename*=UTF-8''" + encodedFilename;
    }

    public StoredObjectMetadata metadata(String storedPath) {
        String objectKey = toObjectKey(storedPath);

        if (!s3Enabled) {
            Path localPath = resolveLocalPath(physicalKey(objectKey));
            if (!Files.exists(localPath)) {
                throw NoSuchKeyException.builder().message("로컬 파일이 없습니다: " + localPath).build();
            }
            String filename = objectKey.substring(objectKey.lastIndexOf('/') + 1);
            try {
                String contentType = Files.probeContentType(localPath);
                return new StoredObjectMetadata(filename, contentType, Files.size(localPath));
            } catch (IOException e) {
                throw new IllegalStateException("로컬 파일 정보를 읽을 수 없습니다: " + localPath, e);
            }
        }

        requireConfiguredBucket();
        HeadObjectResponse response = s3Client.headObject(HeadObjectRequest.builder()
                .bucket(bucket)
                .key(physicalKey(objectKey))
                .build());
        String filename = objectKey.substring(objectKey.lastIndexOf('/') + 1);
        return new StoredObjectMetadata(filename, response.contentType(), response.contentLength());
    }

    public boolean exists(String storedPath) {
        try {
            metadata(storedPath);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) return false;
            throw e;
        }
    }

    public void delete(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) return;
        String objectKey = toObjectKey(storedPath);

        if (!s3Enabled) {
            try {
                Files.deleteIfExists(resolveLocalPath(physicalKey(objectKey)));
            } catch (IOException e) {
                throw new IllegalStateException("로컬 파일을 삭제할 수 없습니다: " + storedPath, e);
            }
            return;
        }

        requireConfiguredBucket();
        s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(physicalKey(objectKey))
                .build());
    }

    public String toObjectKey(String storedPath) {
        if (storedPath == null || storedPath.isBlank()) {
            throw new IllegalArgumentException("파일 경로가 비어 있습니다.");
        }
        String normalized = decodeRepeatedly(storedPath.trim()).replace('\\', '/');
        int queryIndex = normalized.indexOf('?');
        if (queryIndex >= 0) normalized = normalized.substring(0, queryIndex);
        int imageIndex = normalized.indexOf(LEGACY_PREFIX);
        if (imageIndex >= 0) normalized = normalized.substring(imageIndex + LEGACY_PREFIX.length());
        else if (normalized.startsWith("image/")) normalized = normalized.substring("image/".length());
        while (normalized.startsWith("/")) normalized = normalized.substring(1);
        return validateObjectKey(normalized);
    }

    // 상위 폴더 이동(../), 절대 경로, 역슬래시가 들어간 키를 막아 저장소 밖 파일 접근을 차단한다.
    private String validateObjectKey(String objectKey) {
        if (objectKey.isBlank() || objectKey.startsWith("/") || objectKey.contains("\\")
                || objectKey.contains("../") || objectKey.endsWith("/..") || objectKey.equals("..")) {
            throw new IllegalArgumentException("허용되지 않는 파일 경로입니다.");
        }
        return objectKey;
    }

    private String sanitizeSegment(String value) {
        if (value == null) return "";
        return value.trim().replace("/", "_").replace("\\", "_").replace("..", "_");
    }

    private String physicalKey(String objectKey) {
        return keyPrefix.isEmpty() ? objectKey : keyPrefix + "/" + objectKey;
    }

    private String normalizePrefix(String value) {
        if (value == null) return "";
        String normalized = value.trim().replace('\\', '/');
        while (normalized.startsWith("/")) normalized = normalized.substring(1);
        while (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length() - 1);
        if (normalized.contains("..")) {
            throw new IllegalArgumentException("aws.s3.key-prefix에 '..'을 사용할 수 없습니다.");
        }
        return normalized;
    }

    private String sanitizeFilename(String value) {
        String filename = value == null ? "file" : value.replace('\\', '/');
        // 연속 점은 점 하나로 줄여 "식단표..xlsx" 같은 파일명도 확장자를 유지
        filename = filename.substring(filename.lastIndexOf('/') + 1).trim().replaceAll("\\.{2,}", ".");
        return filename.isEmpty() ? "file" : filename;
    }

    // 인코딩된 파일 경로를 원래 경로로 복원한다.
    // 파일명의 +는 공백으로 바꾸지 않고, 더 풀 수 없는 %가 남으면 그 시점의 값을 그대로 쓴다.
    private String decodeRepeatedly(String value) {
        String decoded = value;
        for (int i = 0; i < 3; i++) {
            String next;
            try {
                next = decodePath(decoded);
            } catch (IllegalArgumentException e) {
                break;
            }
            if (next.equals(decoded)) break;
            decoded = next;
        }
        return decoded;
    }

    // URL 인코딩을 한 번만 푸는 메서드 (파일명의 +는 공백으로 바꾸지 않는다)
    private String decodePath(String path) {
        return URLDecoder.decode(path.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    private void requireConfiguredBucket() {
        if (bucket == null || bucket.isBlank()) {
            throw new IllegalStateException("AWS_S3_BUCKET 환경변수 또는 aws.s3.bucket 설정이 필요합니다.");
        }
    }

    /**
     * aws.s3.enabled=false(로컬 실행)일 때만 쓰인다. physicalKey(키 접두사 포함 오브젝트 키)를
     * local.storage.dir 아래의 실제 파일 경로로 변환하며, '..' 등으로 저장 루트 밖으로 벗어나는
     * 경로는 차단한다.
     */
    private Path resolveLocalPath(String physicalKey) {
        Path resolved = localStorageDir.resolve(physicalKey).normalize();
        if (!resolved.startsWith(localStorageDir)) {
            throw new IllegalArgumentException("허용되지 않는 파일 경로입니다.");
        }
        return resolved;
    }

    public record StoredObjectMetadata(String filename, String contentType, long contentLength) {}
}
