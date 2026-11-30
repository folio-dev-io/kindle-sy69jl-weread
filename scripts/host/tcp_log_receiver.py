#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""日志上行通道（电脑侧）。

设备侧执行：
    logcat -v time | busybox nc <PC_IP> 8002

本脚本监听 8002，把收到的内容按连接分段追加到本地文件。

用法：
    python tcp_log_receiver.py 8002 device.log
"""
import socket
import sys
import time


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8002
    outfile = sys.argv[2] if len(sys.argv) > 2 else "device.log"

    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", port))
    srv.listen(4)
    print("LISTEN %d -> %s" % (port, outfile), flush=True)

    with open(outfile, "a", encoding="utf-8", errors="replace") as f:
        while True:
            conn, addr = srv.accept()
            f.write("\n===== STREAM from %s at %s =====\n"
                    % (addr[0], time.strftime("%Y-%m-%d %H:%M:%S")))
            f.flush()
            conn.settimeout(60)
            try:
                while True:
                    chunk = conn.recv(65536)
                    if not chunk:
                        break
                    f.write(chunk.decode("utf-8", "replace"))
                    f.flush()
            except Exception as e:
                f.write("\n===== STREAM END (%s) =====\n" % e)
                f.flush()
            finally:
                conn.close()


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        sys.exit(0)
