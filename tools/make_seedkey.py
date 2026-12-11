#!/usr/bin/env python3
"""把一个 PKCS12 / JKS 密钥库转成应用内嵌格式（Base64 后逐字节异或）。

用法：
    python3 tools/make_seedkey.py novel-writer.jks app/src/main/assets/seedkey.dat

异或流是 (i * 131 + 37) & 0xff，和 SeedApk.keystream() 保持一致。
注意：生成出来的 seedkey.dat 是私钥，不要提交到公开仓库（已在 .gitignore 里）。
"""
import base64
import sys


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__)
        return 2
    src, dst = sys.argv[1], sys.argv[2]
    with open(src, "rb") as f:
        raw = bytearray(f.read())
    for i in range(len(raw)):
        raw[i] ^= (i * 131 + 37) & 0xFF
    with open(dst, "wb") as f:
        f.write(base64.b64encode(bytes(raw)))
    print(f"wrote {dst} ({len(raw)} bytes payload)")


if __name__ == "__main__":
    sys.exit(main())
