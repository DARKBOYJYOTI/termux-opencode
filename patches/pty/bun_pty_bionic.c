#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <pthread.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

#define MAX_PTYS 256
#define MAX_ARGS 128

typedef struct {
    int in_use;
    int master_fd;
    pid_t pid;
    int exited;
    int exit_code;
} PtySlot;

static PtySlot g_slots[MAX_PTYS];
static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;

static int parse_cmdline(const char *cmd, char **argv, int max_args) {
    int argc = 0;
    const char *p = cmd;
    while (*p && argc < max_args - 1) {
        while (*p == ' ' || *p == '\t') p++;
        if (!*p) break;

        size_t cap = 64, len = 0;
        char *arg = (char *)malloc(cap);
        if (!arg) break;

        while (*p && *p != ' ' && *p != '\t') {
            if (*p == '\'') {
                p++;
                while (*p && *p != '\'') {
                    if (len + 2 >= cap) {
                        cap *= 2;
                        char *n = (char *)realloc(arg, cap);
                        if (!n) { free(arg); return argc; }
                        arg = n;
                    }
                    arg[len++] = *p++;
                }
                if (*p == '\'') p++;
            } else if (*p == '\\' && p[1]) {
                p++;
                if (len + 2 >= cap) {
                    cap *= 2;
                    char *n = (char *)realloc(arg, cap);
                    if (!n) { free(arg); return argc; }
                    arg = n;
                }
                arg[len++] = *p++;
            } else {
                if (len + 2 >= cap) {
                    cap *= 2;
                    char *n = (char *)realloc(arg, cap);
                    if (!n) { free(arg); return argc; }
                    arg = n;
                }
                arg[len++] = *p++;
            }
        }
        arg[len] = '\0';
        argv[argc++] = arg;
    }
    argv[argc] = NULL;
    return argc;
}

static void check_child_exit(PtySlot *slot) {
    if (slot->exited || slot->pid <= 0) return;
    int status = 0;
    pid_t r = waitpid(slot->pid, &status, WNOHANG);
    if (r == slot->pid) {
        slot->exited = 1;
        if (WIFEXITED(status)) {
            slot->exit_code = WEXITSTATUS(status);
        } else if (WIFSIGNALED(status)) {
            slot->exit_code = 128 + WTERMSIG(status);
        } else {
            slot->exit_code = 0;
        }
    }
}

int32_t bun_pty_spawn(const char *cmdline, const char *cwd, const char *env_block, int32_t cols, int32_t rows) {
    if (!cmdline || !*cmdline) return -1;

    int master_fd = posix_openpt(O_RDWR | O_NOCTTY);
    if (master_fd < 0) return -1;
    if (grantpt(master_fd) != 0 || unlockpt(master_fd) != 0) {
        close(master_fd);
        return -1;
    }

    char slave_name[256];
    if (ptsname_r(master_fd, slave_name, sizeof(slave_name)) != 0) {
        close(master_fd);
        return -1;
    }

    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ioctl(master_fd, TIOCSWINSZ, &ws);

    pid_t pid = fork();
    if (pid < 0) {
        close(master_fd);
        return -1;
    }

    if (pid == 0) {
        /* Child process */
        close(master_fd);
        setsid();

        int slave_fd = open(slave_name, O_RDWR);
        if (slave_fd < 0) _exit(126);

        ioctl(slave_fd, TIOCSCTTY, 0);
        ioctl(slave_fd, TIOCSWINSZ, &ws);

        dup2(slave_fd, STDIN_FILENO);
        dup2(slave_fd, STDOUT_FILENO);
        dup2(slave_fd, STDERR_FILENO);
        if (slave_fd > STDERR_FILENO) close(slave_fd);

        if (cwd && *cwd) {
            (void)chdir(cwd);
        }

        if (env_block && *env_block) {
            const char *e = env_block;
            while (*e) {
                char *copy = strdup(e);
                if (copy) putenv(copy);
                e += strlen(e) + 1;
            }
        }
        if (!getenv("TERM") || strcmp(getenv("TERM"), "xterm") == 0) {
            setenv("TERM", "xterm-256color", 1);
        }
        if (!getenv("COLORTERM")) {
            setenv("COLORTERM", "truecolor", 1);
        }

        char *argv[MAX_ARGS];
        int argc = parse_cmdline(cmdline, argv, MAX_ARGS);
        if (argc > 0) {
            execvp(argv[0], argv);
        }
        /* Fallback to interactive shell if execvp failed */
        const char *sh = getenv("SHELL");
        if (!sh || !*sh) sh = "/data/data/com.termux/files/usr/bin/bash";
        execl(sh, sh, "-c", cmdline, (char *)NULL);
        _exit(127);
    }

    /* Parent process */
    int flags = fcntl(master_fd, F_GETFL, 0);
    if (flags >= 0) {
        fcntl(master_fd, F_SETFL, flags | O_NONBLOCK);
    }
    int cflags = fcntl(master_fd, F_GETFD, 0);
    if (cflags >= 0) {
        fcntl(master_fd, F_SETFD, cflags | FD_CLOEXEC);
    }

    pthread_mutex_lock(&g_lock);
    int handle = -1;
    for (int i = 0; i < MAX_PTYS; i++) {
        if (!g_slots[i].in_use) {
            g_slots[i].in_use = 1;
            g_slots[i].master_fd = master_fd;
            g_slots[i].pid = pid;
            g_slots[i].exited = 0;
            g_slots[i].exit_code = 0;
            handle = i;
            break;
        }
    }
    pthread_mutex_unlock(&g_lock);

    if (handle < 0) {
        close(master_fd);
        kill(pid, SIGKILL);
        waitpid(pid, NULL, 0);
        return -1;
    }
    return handle;
}

int32_t bun_pty_read(int32_t handle, uint8_t *buf, int32_t len) {
    if (handle < 0 || handle >= MAX_PTYS || !buf || len <= 0) return -1;

    pthread_mutex_lock(&g_lock);
    PtySlot *slot = &g_slots[handle];
    if (!slot->in_use || slot->master_fd < 0) {
        pthread_mutex_unlock(&g_lock);
        return -2;
    }
    int fd = slot->master_fd;
    pthread_mutex_unlock(&g_lock);

    ssize_t n = read(fd, buf, (size_t)len);
    if (n > 0) return (int32_t)n;
    if (n == 0) {
        pthread_mutex_lock(&g_lock);
        check_child_exit(&g_slots[handle]);
        pthread_mutex_unlock(&g_lock);
        return -2;
    }
    if (errno == EAGAIN || errno == EWOULDBLOCK || errno == EINTR) {
        pthread_mutex_lock(&g_lock);
        check_child_exit(&g_slots[handle]);
        int exited = g_slots[handle].exited;
        pthread_mutex_unlock(&g_lock);
        return exited ? -2 : 0;
    }
    /* EIO on PTY master means slave side closed */
    pthread_mutex_lock(&g_lock);
    check_child_exit(&g_slots[handle]);
    pthread_mutex_unlock(&g_lock);
    return -2;
}

int32_t bun_pty_write(int32_t handle, const uint8_t *buf, int32_t len) {
    if (handle < 0 || handle >= MAX_PTYS || !buf || len < 0) return -1;
    if (len == 0) return 0;

    pthread_mutex_lock(&g_lock);
    int fd = (g_slots[handle].in_use) ? g_slots[handle].master_fd : -1;
    pthread_mutex_unlock(&g_lock);
    if (fd < 0) return -1;

    int32_t total = 0;
    int retries = 0;
    while (total < len) {
        ssize_t n = write(fd, buf + total, (size_t)(len - total));
        if (n > 0) {
            total += (int32_t)n;
            retries = 0;
        } else if (n < 0 && errno == EINTR) {
            continue;
        } else if (n < 0 && (errno == EAGAIN || errno == EWOULDBLOCK) && retries < 20) {
            retries++;
            usleep(2000);
        } else {
            return total > 0 ? total : -1;
        }
    }
    return total;
}

int32_t bun_pty_resize(int32_t handle, int32_t cols, int32_t rows) {
    if (handle < 0 || handle >= MAX_PTYS) return -1;

    pthread_mutex_lock(&g_lock);
    int fd = (g_slots[handle].in_use) ? g_slots[handle].master_fd : -1;
    pid_t pid = (g_slots[handle].in_use) ? g_slots[handle].pid : -1;
    pthread_mutex_unlock(&g_lock);
    if (fd < 0) return -1;

    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    int rc = ioctl(fd, TIOCSWINSZ, &ws);
    if (pid > 0) {
        kill(-pid, SIGWINCH);
    }
    return rc == 0 ? 0 : -1;
}

int32_t bun_pty_kill(int32_t handle) {
    if (handle < 0 || handle >= MAX_PTYS) return -1;

    pthread_mutex_lock(&g_lock);
    pid_t pid = (g_slots[handle].in_use) ? g_slots[handle].pid : -1;
    pthread_mutex_unlock(&g_lock);

    if (pid > 0) {
        kill(-pid, SIGHUP);
        kill(-pid, SIGTERM);
        kill(pid, SIGTERM);
    }
    return 0;
}

int32_t bun_pty_get_pid(int32_t handle) {
    if (handle < 0 || handle >= MAX_PTYS) return -1;
    pthread_mutex_lock(&g_lock);
    int32_t pid = g_slots[handle].in_use ? (int32_t)g_slots[handle].pid : -1;
    pthread_mutex_unlock(&g_lock);
    return pid;
}

int32_t bun_pty_get_exit_code(int32_t handle) {
    if (handle < 0 || handle >= MAX_PTYS) return -1;
    pthread_mutex_lock(&g_lock);
    if (!g_slots[handle].in_use) {
        pthread_mutex_unlock(&g_lock);
        return 0;
    }
    check_child_exit(&g_slots[handle]);
    int32_t code = g_slots[handle].exit_code;
    pthread_mutex_unlock(&g_lock);
    return code;
}

void bun_pty_close(int32_t handle) {
    if (handle < 0 || handle >= MAX_PTYS) return;
    pthread_mutex_lock(&g_lock);
    PtySlot *slot = &g_slots[handle];
    if (slot->in_use) {
        if (slot->master_fd >= 0) {
            close(slot->master_fd);
            slot->master_fd = -1;
        }
        if (slot->pid > 0 && !slot->exited) {
            check_child_exit(slot);
        }
        slot->in_use = 0;
        slot->pid = -1;
    }
    pthread_mutex_unlock(&g_lock);
}
