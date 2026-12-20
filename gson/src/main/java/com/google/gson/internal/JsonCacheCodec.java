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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TimeZone;

/**
 * Internal helpers for bounded JSON cache entries and timestamp serialization.
 */
public final class JsonCacheCodec {
  private static final SimpleDateFormat ISO_UTC_FORMAT = createUtcFormat();

  private JsonCacheCodec() {}

  private static SimpleDateFormat createUtcFormat() {
    SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
    fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
    return fmt;
  }

  /**
   * Formats a UTC timestamp for cache entry metadata.
   */
  public static String formatTimestamp(Date timestamp) {
    if (timestamp == null) {
      throw new IllegalArgumentException("timestamp must not be null");
    }
    return ISO_UTC_FORMAT.format(timestamp);
  }

  /**
   * Parses a UTC timestamp previously produced by {@link #formatTimestamp(Date)}.
   */
  public static Date parseTimestamp(String raw) throws ParseException {
    if (raw == null || raw.isEmpty()) {
      throw new IllegalArgumentException("timestamp must not be empty");
    }
    return ISO_UTC_FORMAT.parse(raw);
  }

  /**
   * Resolves the cache file path for a caller-supplied cache key under {@code cacheRoot}.
   */
  public static Path resolveCacheFile(Path cacheRoot, String cacheKey) {
    if (cacheRoot == null) {
      throw new IllegalArgumentException("cacheRoot must not be null");
    }
    if (cacheKey == null || cacheKey.isEmpty()) {
      throw new IllegalArgumentException("cacheKey must not be empty");
    }
    return cacheRoot.resolve(cacheKey + ".json");
  }

  /**
   * Reads a UTF-8 JSON cache file up to {@code maxBytes}, rejecting oversized payloads.
   */
  public static String readBoundedUtf8(Path file, int maxBytes) throws IOException {
    if (maxBytes <= 0) {
      throw new IllegalArgumentException("maxBytes must be positive");
    }
    InputStream in = Files.newInputStream(file);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[4096];
    int total = 0;
    int n;
    while ((n = in.read(buf)) != -1) {
      total += n;
      if (total > maxBytes) {
        throw new IllegalArgumentException("Cache entry exceeds limit of " + maxBytes + " bytes");
      }
      out.write(buf, 0, n);
    }
    in.close();
    return out.toString(StandardCharsets.UTF_8.name());
  }

  /**
   * Parses a strictly positive integer from a cache header value.
   */
  public static OptionalInt parsePositiveInt(String value) {
    if (value == null || value.isEmpty()) {
      return OptionalInt.empty();
    }
    try {
      int parsed = Integer.parseInt(value.trim());
      return parsed > 0 ? OptionalInt.of(parsed) : OptionalInt.empty();
    } catch (NumberFormatException e) {
      return OptionalInt.empty();
    }
  }

  /**
   * Evicts oldest entries from an insertion-ordered map until at most {@code maxEntries} remain.
   */
  public static <K, V> int evictOldest(LinkedHashMap<K, V> cache, int maxEntries) {
    if (cache == null || maxEntries < 0) {
      throw new IllegalArgumentException("Invalid cache eviction arguments");
    }
    int evicted = 0;
    Iterator<Map.Entry<K, V>> it = cache.entrySet().iterator();
    while (cache.size() > maxEntries && it.hasNext()) {
      it.next();
      it.remove();
      evicted++;
    }
    return evicted;
  }
}
