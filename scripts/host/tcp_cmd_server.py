#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""命令下行通道（电脑侧）。

设备侧执行：
    busybox nc <PC_IP> 9002 | sh

本脚本监听 9002，把命令文件的当前内容发给设备；之后文件每追加一段，
就把新增部分继续发下去。相当于一个"文件驱动的交互式 shell"。

用法：
    python tcp_cmd_server.py 9002 commands.sh
"""
import os
import socket
import sys
import time


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 9002
    cmdfile = sys.argv[2] if len(sys.argv) > 2 else "commands.sh"

    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("0.0.0.0", port))
    srv.listen(1)
    print("LISTEN %d, waiting for device..." % port, flush=True)

    conn, addr = srv.accept()
    print("ACCEPT %s" % (addr,), flush=True)
    conn.settimeout(None)

    sent = 0
    if os.path.exists(cmdfile):
        data = open(cmdfile, "rb").read()
        if data:
            conn.sendall(data if data.endswith(b"\n") else data + b"\n")
        sent = len(data)
        print("SENT_INITIAL %d" % sent, flush=True)

    last = sent
    try:
        while True:
            time.sleep(0.5)
            if not os.path.exists(cmdfile):
                continue
            data = open(cmdfile, "rb").read()
            if len(data) > last:
                chunk = data[last:]
                if not chunk.endswith(b"\n"):
                    chunk += b"\n"
                conn.sendall(chunk)
                print("SENT_APPEND %d" % len(chunk), flush=True)
                last = len(data)
    except KeyboardInterrupt:
        print("bye", flush=True)
    finally:
        conn.close()
        srv.close()


if __name__ == "__main__":
    main()
