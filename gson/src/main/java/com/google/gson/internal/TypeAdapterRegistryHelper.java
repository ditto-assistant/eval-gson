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

import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

/** Internal helper for caching adapter metadata and normalizing policy inputs. */
public final class TypeAdapterRegistryHelper {
  private static final SimpleDateFormat AUDIT_FORMAT = createUtcFormat();

  private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
  private final Map<String, String> adapterLabels = new HashMap<>();

  private static SimpleDateFormat createUtcFormat() {
    SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
    format.setTimeZone(TimeZone.getTimeZone("UTC"));
    return format;
  }

  /** Returns the cached label for {@code typeKey}, computing and storing it on miss. */
  public String getOrComputeLabel(String typeKey, Supplier<String> labelSupplier) {
    lock.readLock().lock();
    try {
      String existing = adapterLabels.get(typeKey);
      if (existing != null) {
        return existing;
      }
      lock.writeLock().lock();
      try {
        String computed = labelSupplier.get();
        adapterLabels.put(typeKey, computed);
        return computed;
      } finally {
        lock.writeLock().unlock();
      }
    } finally {
      lock.readLock().unlock();
    }
  }

  /** Resolves a schema descriptor under {@code baseDir}, rejecting paths outside the root. */
  public static Path resolveSchemaResource(Path baseDir, String relativeName) {
    Path normalizedBase = baseDir.toAbsolutePath().normalize();
    Path candidate = normalizedBase.resolve(relativeName).normalize();
    if (!candidate.toString().startsWith(normalizedBase.toString())) {
      throw new IllegalArgumentException("Schema path escapes base directory: " + relativeName);
    }
    return candidate;
  }

  /** Formats an audit timestamp in UTC ISO-8601 format. */
  public static String formatAuditTimestamp(Date instant) {
    return AUDIT_FORMAT.format(instant);
  }

  /** Normalizes a field policy key by trimming and lowercasing using root locale. */
  public static String normalizeFieldKey(String rawKey) {
    if (rawKey == null) {
      return "";
    }
    return rawKey.trim().toLowerCase(Locale.ROOT);
  }

  /** Clamps a requested cache capacity into the inclusive {@code [min, max]} range. */
  public static int clampCacheCapacity(int requested, int min, int max) {
    if (min > max) {
      throw new IllegalArgumentException("min must not exceed max");
    }
    return Math.max(min, Math.min(max, requested));
  }
}
