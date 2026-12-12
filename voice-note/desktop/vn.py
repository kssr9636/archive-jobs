# 말로 쓰는 기록장 - 컴퓨터용 변환 도우미
# 사용: python vn.py download <모델>
#       python vn.py run <녹음 파일> <저장할 txt> <모델>
# 진행 상황은 한 줄에 하나씩 JSON으로 알립니다.
import json, os, sys, time


def say(**k):
    sys.stdout.write(json.dumps(k, ensure_ascii=True) + '\n')
    sys.stdout.flush()


def hms(s):
    s = int(s)
    return f'{s // 3600:02d}:{s % 3600 // 60:02d}:{s % 60:02d}'


def model_of(name):
    from faster_whisper import WhisperModel
    threads = max(1, (os.cpu_count() or 4) - 1)
    return WhisperModel(name, device='cpu', compute_type='int8', cpu_threads=threads)


def download(name):
    say(stage='model', msg='downloading')
    model_of(name)
    say(stage='done')


def run(src, out, name):
    from faster_whisper.audio import decode_audio
    t0 = time.time()
    say(stage='load')
    model = model_of(name)
    say(stage='read')
    audio = decode_audio(src)
    total = max(1.0, len(audio) / 16000)
    say(stage='transcribe', total=total)
    segs, _ = model.transcribe(audio, language='ko', vad_filter=True, beam_size=5,
                               condition_on_previous_text=False)
    lines, last = [], -1.0
    for s in segs:
        text = s.text.strip()
        if text:
            lines.append(f'[{hms(s.start)}] {text}')
        if s.end - last >= 5 or s.end >= total - 1:
            last = s.end
            say(stage='progress', done=min(s.end, total), total=total, elapsed=time.time() - t0)
    name_only = os.path.basename(src)
    head = f'{os.path.splitext(name_only)[0]} 변환본\n원본: {name_only}\n길이: {hms(total)}\n\n'
    tmp = out + '.tmp'
    with open(tmp, 'w', encoding='utf-8-sig', newline='\r\n') as f:
        f.write(head + '\n'.join(lines) + '\n')
    os.replace(tmp, out)
    say(stage='done', total=total, took=time.time() - t0, lines=len(lines))


if __name__ == '__main__':
    try:
        if sys.argv[1] == 'download':
            download(sys.argv[2])
        elif sys.argv[1] == 'run':
            run(sys.argv[2], sys.argv[3], sys.argv[4])
        else:
            raise SystemExit('unknown command')
    except Exception as e:
        say(stage='error', msg=f'{type(e).__name__}: {e}'[:400])
        sys.exit(1)
