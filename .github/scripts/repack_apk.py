#!/usr/bin/env python3
import sys
import zipfile


def main():
    src, dst = sys.argv[1], sys.argv[2]
    with zipfile.ZipFile(src, "r") as zin, zipfile.ZipFile(
        dst, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9
    ) as zout:
        for item in zin.infolist():
            if item.filename.startswith("META-INF/"):
                continue
            data = zin.read(item.filename)
            zi = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            zi.external_attr = item.external_attr
            if item.filename == "resources.arsc":
                zi.compress_type = zipfile.ZIP_STORED
            elif item.filename.endswith(".so"):
                zi.compress_type = zipfile.ZIP_DEFLATED
            else:
                zi.compress_type = item.compress_type
            zout.writestr(zi, data)


if __name__ == "__main__":
    main()
