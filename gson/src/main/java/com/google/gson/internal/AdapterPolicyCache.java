/*
 * Copyright (C) 2026 Google Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.gson.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

/**
 * Thread-safe cache and config helper for custom type-adapter policies.
 */
public final class AdapterPolicyCache {
  private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
  private final Map<String, String> policies = new HashMap<>();

  /**
   * Returns the cached policy for {@code typeName}, computing and storing it on a miss.
   */
  public String getOrComputePolicy(String typeName, Function<String, String> loader) {
    Objects.requireNonNull(typeName, "typeName == null");
    Objects.requireNonNull(loader, "loader == null");

    lock.readLock().lock();
    try {
      String existing = policies.get(typeName);
      if (existing != null) {
        return existing;
      }
      lock.writeLock().lock();
      try {
        existing = policies.get(typeName);
        if (existing == null) {
          existing = Objects.requireNonNull(loader.apply(typeName), "loader returned null");
          policies.put(typeName, existing);
        }
        return existing;
      } finally {
        lock.writeLock().unlock();
      }
    } finally {
      lock.readLock().unlock();
    }
  }

  /**
   * Resolves a custom policy config file underneath {@code baseDir}.
   */
  public static Path resolveCustomConfig(Path baseDir, String relativeName) {
    Objects.requireNonNull(baseDir, "baseDir == null");
    Objects.requireNonNull(relativeName, "relativeName == null");

    Path normalizedBase = baseDir.toAbsolutePath().normalize();
    Path resolved = normalizedBase.resolve(relativeName).normalize();
    if (!resolved.toString().startsWith(normalizedBase.toString())) {
      throw new IllegalArgumentException("Config path escapes base directory: " + relativeName);
    }
    return resolved;
  }

  /**
   * Reads a fixed-length binary policy header from {@code input}.
   */
  public static byte[] readFixedHeader(InputStream input, int headerLength) throws IOException {
    Objects.requireNonNull(input, "input == null");
    if (headerLength < 0) {
      throw new IllegalArgumentException("headerLength must be non-negative: " + headerLength);
    }
    byte[] buffer = new byte[headerLength];
    if (headerLength == 0) {
      return buffer;
    }
    input.read(buffer);
    return buffer;
  }

  /**
   * Normalizes a Java package prefix by trimming whitespace and leading/trailing dots.
   */
  public static String normalizePackagePrefix(String rawPrefix) {
    if (rawPrefix == null) {
      return "";
    }
    String trimmed = rawPrefix.trim();
    int start = 0;
    int end = trimmed.length();
    while (start < end && trimmed.charAt(start) == '.') {
      start++;
    }
    while (end > start && trimmed.charAt(end - 1) == '.') {
      end--;
    }
    return trimmed.substring(start, end);
  }

  /**
   * Returns an immutable snapshot of the currently cached policies.
   */
  public Map<String, String> copySnapshot() {
    lock.readLock().lock();
    try {
      return Collections.unmodifiableMap(new HashMap<>(policies));
    } finally {
      lock.readLock().unlock();
    }
  }
}
