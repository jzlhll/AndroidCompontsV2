#!/usr/bin/env python3

from contextlib import contextmanager
import signal
import sys

from build_apk_for_install import main as build_and_upload
from build_apk_for_install import upload_apk_chunks


@contextmanager
def finish_merge():
    interrupted = False

    def wait_for_result(_signum, _frame):
        nonlocal interrupted
        interrupted = True

    # 合并开始后等待手机返回结果，再停止向其余手机发送。
    original_handler = signal.signal(signal.SIGINT, wait_for_result)
    try:
        yield
    except Exception as error:
        if interrupted:
            raise KeyboardInterrupt(f"Merge failed: {error}") from None
        raise
    else:
        if interrupted:
            raise KeyboardInterrupt("APK received. Stopped after completing the merge.")
    finally:
        signal.signal(signal.SIGINT, original_handler)


def upload_to_receiver(apk, _build_info, phone):
    upload_apk_chunks(apk, phone, required_mode="Receiver", merge_guard=finish_merge)


if __name__ == "__main__":
    try:
        sys.exit(build_and_upload(
            upload=upload_to_receiver,
            description="编译指定的 Gradle 子项目，并将 APK 发送到 MyDroid 的「主机 → 网页-文件接收」。",
        ))
    except KeyboardInterrupt as error:
        print(str(error) or "Interrupted", file=sys.stderr)
        sys.exit(130)
