#ifndef TCP_UTIL_H_20220921
#define TCP_UTIL_H_20220921

/** \file tcputil.h */

#include <stdlib.h>

#ifdef __cplusplus
extern "C" {
#endif
#if 0
}
#endif


/** create socket and connect to TCP port with timeout, supporting both IPV6 and IPV4.
 * Enable TCP_NODELAY option.
 * \param[in] hostname host name
 * \param[in] port port number or port name
 * \param[in] timeout_msec timeout in milliseconds, -1 means use OS defaults
 * \return file descriptor or -1 in case of error
 */
int tcp_connect(const char *hostname, const char *port, int timeout_msec);

/** create and bind TCP listen socket.
 * Enable TCP_NODELAY option.
 * \param[in] port port number or port name
 * \param[in] listen_address optional listen address. If NULL, bind to any address
 * \return file descriptor or -1 in case of error
 */
int tcp_listen(const char *port, const char *listen_address);

/** accept an incoming connection and enable TCP_NODELAY
 * \param[in] lfd listen socket
 * \return file descriptor of accepted connection or -1 in case of error
 */
int tcp_accept(int lfd);

/** determine peer IP address and port number
 * \param[in] lfd listen socket
 * \param[out] ip IPv4 or IPv6 IP address, should be at least INET6_ADDRSTRLEN=46 bytes in size
 * \param[in] size size of ip in bytes
 * \param[out] port port number
 * \return 0 if successful -1 in case of error
 */
int tcp_peername(int lfd, char *ip, size_t size, unsigned short *port);

/** send data on tcp link. A timeout is returned if there is no progress for \a timeout_msec milliseconds.
 * \param[in] fd file descriptor of socket
 * \param[in] buffer data to be sent
 * \param[in] size number of bytes to be sent
 * \param[in] timeout_msec idle timeout in milliseconds or -1 for infinite timeout
 * \return number of bytes sent. A short number indicates timeout or error.
 */
ssize_t tcp_send(int fd, const void *buffer, ssize_t size, int timeout_msec);

/** receive data on tcp link. A timeout is returned if there is no progress for \a timeout_msec milliseconds.
 * \param[in] fd file descriptor of socket
 * \param[out] buffer buffer for receiving data
 * \param[in] size size of \a data in bytes
 * \param[in] timeout_msec idle timeout in milliseconds or -1 for infinite timeout
 * \return number of bytes received. A short receive indicates timeout, EOF or error.
 * If no byte was received, 0 indicates EOF and -1 indicates error and -2 indicates timeout.
 */
ssize_t tcp_recv(int fd, void *buffer, ssize_t size, int timeout_msec);

/** read data on tcp link without removing it from the input queue.
 * A timeout is returned if there is no progress for \a timeout_msec milliseconds.
 * \param[in] fd file descriptor of socket
 * \param[out] buffer buffer for receiving data
 * \param[in] size size of \a data in bytes
 * \param[in] timeout_msec idle timeout in milliseconds or -1 for infinite timeout
 * \return number of bytes received. A short receive does not indicate timeout, EOF or error
 * If no byte was received, 0 indicates EOF and -1 indicates error and -2 indicates timeout.
 */
ssize_t tcp_peek(int fd, void *buffer, ssize_t size, int timeout_msec);

#ifdef __cplusplus
}
#endif

#endif
