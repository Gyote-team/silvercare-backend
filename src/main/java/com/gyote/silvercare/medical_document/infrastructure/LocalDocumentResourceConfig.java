package com.gyote.silvercare.medical_document.infrastructure;

import com.gyote.silvercare.global.config.ConditionalOnStorageType;
import com.gyote.silvercare.global.config.StorageType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/** 로컬 개발 저장소의 문서·렌더링 페이지를 브라우저에서 표시한다. */
@Configuration
@ConditionalOnStorageType(StorageType.LOCAL)
public class LocalDocumentResourceConfig implements WebMvcConfigurer {

    private static final String DEFAULT_ROOT = "./data/object-storage";

    private final String resourceLocation;

    public LocalDocumentResourceConfig(
            @Value("${silvercare.storage.local-root:./data/object-storage}") String localRoot
    ) {
        String effectiveRoot = localRoot == null || localRoot.isBlank() ? DEFAULT_ROOT : localRoot;
        String location = Path.of(effectiveRoot).toAbsolutePath().normalize().toUri().toString();
        // 첫 업로드 전 폴더가 없어도 파일이 아닌 디렉터리 URI로 등록한다.
        this.resourceLocation = location.endsWith("/") ? location : location + "/";
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/api/local-documents/**", "/local-documents/**")
                .addResourceLocations(resourceLocation)
                .setCachePeriod(0);
    }
}
