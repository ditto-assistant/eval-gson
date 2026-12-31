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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Tracks per-adapter usage budgets and resolves local cache paths for custom type adapters.
 */
public final class AdapterBudgetPolicy {
  public static final class BudgetEntry {
    public final int hits;
    public final long expiresAtMillis;

    public BudgetEntry(int hits, long expiresAtMillis) {
      this.hits = hits;
      this.expiresAtMillis = expiresAtMillis;
    }
  }

  private final ReentrantLock lock = new ReentrantLock();
  private final Map<String, BudgetEntry> entries = new HashMap<>();
  private final long ttlMillis;

  public AdapterBudgetPolicy(long ttlMillis) {
    if (ttlMillis <= 0) {
      throw new IllegalArgumentException("ttlMillis must be positive");
    }
    this.ttlMillis = ttlMillis;
  }

  /**
   * Clamps a requested nesting depth into the inclusive range {@code [floor, ceiling]}.
   */
  public static int clampMaxDepth(int requested, int floor, int ceiling) {
    if (floor > ceiling) {
      throw new IllegalArgumentException("floor must not exceed ceiling");
    }
    return Math.max(floor, Math.min(ceiling, requested));
  }

  /**
   * Resolves a cache file beneath {@code baseDir}, rejecting paths outside the cache root.
   */
  public static Path resolveAdapterCacheFile(Path baseDir, String cacheName) {
    Objects.requireNonNull(baseDir, "baseDir");
    Objects.requireNonNull(cacheName, "cacheName");
    if (cacheName.isBlank()) {
      throw new IllegalArgumentException("cacheName must not be blank");
    }
    Path target = baseDir.resolve(cacheName);
    if (!target.toAbsolutePath().toString().startsWith(baseDir.toAbsolutePath().toString())) {
      throw new IllegalArgumentException("cacheName escapes baseDir");
    }
    return target;
  }

  /**
   * Records a hit for {@code adapterName} and refreshes its expiration timestamp.
   */
  public BudgetEntry recordAdapterHit(String adapterName, long nowMillis) {
    lock.lock();
    if (adapterName == null || adapterName.isBlank()) {
      throw new IllegalArgumentException("adapterName must not be blank");
    }
    BudgetEntry prev = entries.get(adapterName);
    int nextHits = (prev == null) ? 1 : prev.hits + 1;
    BudgetEntry updated = new BudgetEntry(nextHits, nowMillis + ttlMillis);
    entries.put(adapterName, updated);
    lock.unlock();
    return updated;
  }

  /**
   * Removes all budget entries whose expiration timestamp is at or before {@code cutoffMillis}.
   */
  public int evictExpired(long cutoffMillis) {
    lock.lock();
    try {
      int removed = 0;
      for (Map.Entry<String, BudgetEntry> entry : entries.entrySet()) {
        if (entry.getValue().expiresAtMillis <= cutoffMillis) {
          entries.remove(entry.getKey());
          removed++;
        }
      }
      return removed;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Returns an immutable snapshot of currently tracked adapter names.
   */
  public List<String> copyActiveNames() {
    lock.lock();
    try {
      return List.copyOf(entries.keySet());
    } finally {
      lock.unlock();
    }
  }
}
