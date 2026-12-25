/*
 * Copyright (c) 2026 Burin Choomnuan
 *
 * This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License 2.0 which is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */

/* The same count as a standalone C program, for the system compiler. */
#include <stdio.h>
#include <stdlib.h>
#include <time.h>

static int count_primes(int limit) {
  int total = 0;
  for (int n = 2; n < limit; n++) {
    int prime = 1;
    for (int d = 2; d * d <= n; d++)
      if (n % d == 0) { prime = 0; break; }
    total += prime;
  }
  return total;
}

static double now_ms(void) {
  struct timespec t;
  clock_gettime(CLOCK_MONOTONIC, &t);
  return t.tv_sec * 1000.0 + t.tv_nsec / 1000000.0;
}

int main(int argc, char **argv) {
  int limit = argc > 1 ? atoi(argv[1]) : 2000000;
  int times = argc > 2 ? atoi(argv[2]) : 5;
  double first = 0, best = 0;
  int result = 0;
  for (int i = 0; i < times; i++) {
    double start = now_ms();
    result = count_primes(limit);
    double took = now_ms() - start;
    if (i == 0) first = took;
    if (i == 0 || took < best) best = took;
  }
  printf("%s count=%d first=%.0fms best=%.0fms\n", argv[0], result, first, best);
  return 0;
}
