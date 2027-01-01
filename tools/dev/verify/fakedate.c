/* The calendar of one program moved by LC_FAKE_OFFSET seconds, on a throwaway runner only. Only the wall clock moves: the monotonic clock, sleeps and
 * timeouts stay real. libfaketime 0.9.10 also bends waits that use the monotonic clock (Object.wait and parkNanos came back at once).
 * A wait until a moment of the wall clock (LockSupport.parkUntil) gets its moment moved back; such a moment is known by its size, as the monotonic
 * clock counts from the machine's start. */
#define _GNU_SOURCE
#include <dlfcn.h>
#include <pthread.h>
#include <stdlib.h>
#include <sys/syscall.h>
#include <sys/time.h>
#include <time.h>
#include <unistd.h>

static long offset(void) {
    static long value;
    static int known;
    if (!known) {
        const char *s = getenv("LC_FAKE_OFFSET");
        value = s ? atol(s) : 0;
        known = 1;
    }
    return value;
}

int clock_gettime(clockid_t id, struct timespec *ts) {
    static int (*real)(clockid_t, struct timespec *);
    if (!real) real = dlsym(RTLD_NEXT, "clock_gettime");
    int r = real ? real(id, ts) : (int) syscall(SYS_clock_gettime, id, ts);
    if (r == 0 && (id == CLOCK_REALTIME || id == CLOCK_REALTIME_COARSE)) ts->tv_sec += offset();
    return r;
}

int gettimeofday(struct timeval *restrict tv, void *restrict tz) {
    struct timespec ts;
    (void) tz;
    clock_gettime(CLOCK_REALTIME, &ts);
    if (tv) { tv->tv_sec = ts.tv_sec; tv->tv_usec = ts.tv_nsec / 1000; }
    return 0;
}

time_t time(time_t *out) {
    struct timespec ts;
    clock_gettime(CLOCK_REALTIME, &ts);
    if (out) *out = ts.tv_sec;
    return ts.tv_sec;
}

int pthread_cond_timedwait(pthread_cond_t *restrict c, pthread_mutex_t *restrict m, const struct timespec *restrict until) {
    static int (*real)(pthread_cond_t *, pthread_mutex_t *, const struct timespec *);
    if (!real) real = dlvsym(RTLD_NEXT, "pthread_cond_timedwait", "GLIBC_2.3.2");
    struct timespec t = *until;
    if (t.tv_sec > 1000000000L) t.tv_sec -= offset();
    return real(c, m, &t);
}
