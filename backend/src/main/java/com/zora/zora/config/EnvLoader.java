package com.zora.zora.config;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class EnvLoader {

    private final Map<String, String> variables = new HashMap<>();

    private EnvLoader() {
        loadFromClasspath();
        loadFromFile(Path.of(".env"));
        loadFromFile(Path.of("backend", ".env"));
        loadFromFile(Path.of("src", "main", "resources", ".env"));
    }

    private static class Holder {
        private static final EnvLoader INSTANCE = new EnvLoader();
    }

    public static EnvLoader getInstance() {
        return Holder.INSTANCE;
    }

    public String get(String key) {
        String value = System.getenv(key);
        if (value != null && !value.isBlank()) {
            return value;
        }
        value = variables.get(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing environment variable: " + key);
        }
        return value;
    }

    private void loadFromClasspath() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(".env")) {
            if (in != null) {
                readVariables(in);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read optional .env resource", e);
        }
    }

    private void loadFromFile(Path path) {
        if (!Files.isRegularFile(path)) {
            return;
        }
        try (InputStream in = Files.newInputStream(path)) {
            readVariables(in);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read optional .env file: " + path, e);
        }
    }

    private void readVariables(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) {
                continue;
            }
            int index = line.indexOf('=');
            variables.put(line.substring(0, index).trim(), line.substring(index + 1).trim());
        }
    }
}