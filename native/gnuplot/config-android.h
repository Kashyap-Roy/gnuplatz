/* GNUPLATZ: hand-audited Android configuration for gnuplot 6.0.5.
 *
 * Deliberately absent: PIPES, HAVE_POPEN, HAVE_PCLOSE, HAVE_FORK,
 * HAVE_VFORK, HAVE_EXTERNAL_FUNCTIONS, HAVE_DLFCN_H, HAVE_LIBZ, HAVE_LUA,
 * HAVE_GD_*, HAVE_CAIRO*, READLINE history, and every GUI toolkit.
 * Only the SVG terminal is compiled (see src/term.h).
 */
#ifndef GNUPLATZ_CONFIG_H
#define GNUPLATZ_CONFIG_H

#define PACKAGE "gnuplot"
#define PACKAGE_BUGREPORT ""
#define PACKAGE_NAME "gnuplot"
#define PACKAGE_STRING "gnuplot 6.0.5"
#define PACKAGE_TARNAME "gnuplot"
#define PACKAGE_URL ""
#define PACKAGE_VERSION "6.0.5"
#define VERSION "6.0.5"
#define VERSION_MAJOR "6.0"
#define PATCHLEVEL "5"
#define DIST_CONTACT "https://github.com/Kashyap-Roy/gnuplatz"

#define STDC_HEADERS 1
#define X_DISPLAY_MISSING 1
#define NO_BITMAP_SUPPORT 1
#define MALLOC_ZERO_RETURNS_ZERO 1
#define WITH_EXTRA_COORDINATE 1
#define WITH_CHI_SHAPES 1
#define USE_POLAR_GRID 1
#define USE_STATS 1
#define READLINE 1

/* Headers present in Android API 26 bionic. */
#define HAVE_DIRENT_H 1
#define HAVE_ERRNO_H 1
#define HAVE_FENV_H 1
#define HAVE_FLOAT_H 1
#define HAVE_INTTYPES_H 1
#define HAVE_LANGINFO_H 1
#define HAVE_LIMITS_H 1
#define HAVE_LOCALE_H 1
#define HAVE_MATH_H 1
#define HAVE_POLL_H 1
#define HAVE_STDINT_H 1
#define HAVE_STDIO_H 1
#define HAVE_STDLIB_H 1
#define HAVE_STRINGS_H 1
#define HAVE_STRING_H 1
#define HAVE_SYS_IOCTL_H 1
#define HAVE_SYS_PARAM_H 1
#define HAVE_SYS_SELECT_H 1
#define HAVE_SYS_STAT_H 1
#define HAVE_SYS_TIME_H 1
#define HAVE_SYS_TYPES_H 1
#define HAVE_SYS_UTSNAME_H 1
#define HAVE_SYS_WAIT_H 1
#define HAVE_TERMIOS_H 1
#define HAVE_TIME_H 1
#define HAVE_UNISTD_H 1
#define HAVE_WCHAR_H 1

/* Functions present in Android API 26 bionic. */
#define HAVE_ATEXIT 1
#define HAVE_CABS 1
#define HAVE_CBRT 1
#define HAVE_CEXP 1
#define HAVE_CLOG 1
#define HAVE_COMPLEX_H 1
#define HAVE_CSQRT 1
#define HAVE_DECL_SIGNGAM 1
#define HAVE_ERF 1
#define HAVE_ERFC 1
#define HAVE_FDOPEN 1
#define HAVE_FSEEKO 1
#define HAVE_GETCWD 1
#define HAVE_JN 1
#define HAVE_LGAMMA 1
#define HAVE_MEMCPY 1
#define HAVE_MEMMOVE 1
#define HAVE_MEMSET 1
#define HAVE_OFF_T 1
#define HAVE_POLL 1
#define HAVE_SELECT 1
#define HAVE_SETVBUF 1
#define HAVE_SIGSETJMP 1
#define HAVE_SLEEP 1
#define HAVE_STPCPY 1
#define HAVE_STRCASECMP 1
#define HAVE_STRCHR 1
#define HAVE_STRCSPN 1
#define HAVE_STRDUP 1
#define HAVE_STRERROR 1
#define HAVE_STRINGIZE 1
#define HAVE_STRNCASECMP 1
#define HAVE_STRNDUP 1
#define HAVE_STRNLEN 1
#define HAVE_STRRCHR 1
#define HAVE_STRSTR 1
#define HAVE_STRUCT_TM_TM_GMTOFF 1
#define HAVE_TCGETATTR 1
#define HAVE_TGAMMA 1
#define HAVE_UNAME 1
#define HAVE_USLEEP 1
#define HAVE_VFPRINTF 1
#define HAVE_WCWIDTH 1
#define SELECT_TYPE_ARG1 int
#define SELECT_TYPE_ARG234 (fd_set *)
#define SELECT_TYPE_ARG5 (struct timeval *)

#endif /* GNUPLATZ_CONFIG_H */
