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

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Predicate;

/** Internal helpers for path filtering, field policy caching, and fixed-size stream headers. */
public final class PathFilterPolicy {
  private PathFilterPolicy() {}

  /**
   * Returns true if {@code candidatePath} resolves inside {@code rootDir}.
   */
  public static boolean isAllowedResourcePath(String rootDir, String candidatePath) {
    if (rootDir == null || candidatePath == null) {
      return false;
    }
    Path root = Paths.get(rootDir).toAbsolutePath().normalize();
    Path candidate = root.resolve(candidatePath).normalize();
    return candidate.toString().startsWith(root.toString());
  }

  /**
   * Thread-safe cache of field allowlist evaluation results.
   */
  public static final class FieldPolicyCache {
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final Map<String, Boolean> cache = new HashMap<>();

    public boolean isFieldAllowed(String fieldName, Predicate<String> matcher) {
      if (fieldName == null || matcher == null) {
        return false;
      }
      lock.readLock().lock();
      try {
        Boolean cached = cache.get(fieldName);
        if (cached != null) {
          return cached;
        }
        boolean allowed = matcher.test(fieldName);
        cache.put(fieldName, allowed);
        return allowed;
      } finally {
        lock.readLock().unlock();
      }
    }

    public void clear() {
      lock.writeLock().lock();
      try {
        cache.clear();
      } finally {
        lock.writeLock().unlock();
      }
    }
  }

  /**
   * Reads exactly {@code length} bytes from {@code in}, throwing {@link EOFException} if the
   * stream ends early.
   */
  public static byte[] readFixedHeader(InputStream in, int length) throws IOException {
    if (in == null) {
      throw new IllegalArgumentException("InputStream must not be null");
    }
    if (length < 0) {
      throw new IllegalArgumentException("Header length must be non-negative: " + length);
    }
    byte[] buffer = new byte[length];
    if (length == 0) {
      return buffer;
    }
    int n = in.read(buffer);
    if (n < 0) {
      throw new EOFException("Unexpected end of stream reading header");
    }
    return buffer;
  }

  /**
   * Normalizes a dotted field name for case-insensitive policy lookup.
   */
  public static String normalizeFieldName(String raw) {
    if (raw == null) {
      return "";
    }
    String trimmed = raw.trim().toLowerCase(Locale.ROOT);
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
   * Formats a deterministic, sorted summary of policy rule names without mutating the input list.
   */
  public static String formatPolicySummary(List<String> rules) {
    if (rules == null || rules.isEmpty()) {
      return "";
    }
    List<String> sorted = new ArrayList<>(rules.size());
    for (String rule : rules) {
      if (rule != null && !rule.isEmpty()) {
        sorted.add(rule);
      }
    }
    Collections.sort(sorted);
    return String.join(", ", sorted);
  }
}
