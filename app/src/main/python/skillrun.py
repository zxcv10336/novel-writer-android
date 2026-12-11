# 内置 CPython 入口：给 Skill 里的脚本一个可控的运行沙盒
# 只做三件事：切工作目录、收 stdout/stderr、把异常转成文本回传，不吞错误也不改脚本逻辑。
import io
import json
import os
import runpy
import sys
import traceback


def run(script, cwd, args_json, env_json=None):
    out = io.StringIO()
    err = io.StringIO()
    old_out, old_err = sys.stdout, sys.stderr
    sys.stdout, sys.stderr = out, err
    saved_env = {}
    try:
        extra = json.loads(env_json) if env_json else {}
    except Exception:
        extra = {}
    if isinstance(extra, dict):
        for k, v in extra.items():
            saved_env[k] = os.environ.get(k)
            os.environ[str(k)] = "" if v is None else str(v)
    code = 0
    try:
        if cwd and os.path.isdir(cwd):
            os.chdir(cwd)
            if cwd not in sys.path:
                sys.path.insert(0, cwd)
        try:
            args = json.loads(args_json) if args_json else []
        except Exception:
            args = [args_json]
        if not isinstance(args, list):
            args = [str(args)]
        sys.argv = [os.path.basename(script)] + [str(a) for a in args]
        runpy.run_path(script, run_name="__main__")
    except SystemExit as e:
        code = e.code if isinstance(e.code, int) else (0 if e.code is None else 1)
    except BaseException:
        traceback.print_exc()
        code = 1
    finally:
        sys.stdout, sys.stderr = old_out, old_err
        for k, v in saved_env.items():
            if v is None:
                os.environ.pop(k, None)
            else:
                os.environ[k] = v
    return json.dumps({
        "code": code,
        "out": out.getvalue(),
        "err": err.getvalue(),
        "version": sys.version.split()[0],
        "cwd": os.getcwd(),
    })


def info():
    return json.dumps({"version": sys.version.split()[0], "executable": sys.executable})
