#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""串口单向监听（电脑侧）。改造第一步只跑这个，确认能看到 u-boot 输出。

用法：
    python serial_listen.py COM4 115200
    python serial_listen.py /dev/ttyUSB0 115200

注意：
- 只读不写。确认有输出之后，再考虑发送命令。
- 如果收到大量 0x00，通常是 GND 没共地，或 TX/RX 接反。
"""
import sys

try:
    import serial
except ImportError:
    raise SystemExit("需要 pyserial：pip install pyserial")


def main():
    port = sys.argv[1] if len(sys.argv) > 1 else "COM4"
    baud = int(sys.argv[2]) if len(sys.argv) > 2 else 115200

    ser = serial.Serial(port, baud, timeout=0.2)
    ser.reset_input_buffer()
    print("[listening %s @ %d, Ctrl-C to stop]" % (port, baud), flush=True)
    try:
        while True:
            data = ser.read(4096)
            if data:
                sys.stdout.write(data.decode("ascii", "replace"))
                sys.stdout.flush()
    except KeyboardInterrupt:
        pass
    finally:
        ser.close()


if __name__ == "__main__":
    main()
