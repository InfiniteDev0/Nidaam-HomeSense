package com.nidaam.homesense.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/** Serves product photos at /media/photos/{file name} straight from the photos folder (see PhotoLibrary). */
@Configuration
public class PhotoConfig implements WebMvcConfigurer {

    private final Path folder;

    public PhotoConfig(@Value("${homesense.photos.dir:../photos}") String dir) {
        this.folder = Path.of(dir).toAbsolutePath().normalize();
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/media/photos/**")
                .addResourceLocations(folder.toUri().toString())
                .setCachePeriod(3600);
    }
}
