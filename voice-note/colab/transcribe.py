# 구글 드라이브의 녹음 파일을 글로 바꿔, 같은 폴더에 "○○ 변환본.txt"로 저장합니다.
import os, sys, time

AUDIO_EXT = ('.m4a', '.mp3', '.wav', '.aac', '.ogg', '.flac', '.wma', '.webm', '.mp4', '.amr', '.3gp')
SUFFIX = ' 변환본.txt'


def hms(s):
    s = int(s)
    return f'{s // 3600:02d}:{s % 3600 // 60:02d}:{s % 60:02d}'


def find_audio(root):
    found = []
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if not x.startswith('.') and x != 'Colab Notebooks']
        for f in sorted(files):
            if f.lower().endswith(AUDIO_EXT):
                p = os.path.join(d, f)
                out = os.path.splitext(p)[0] + SUFFIX
                found.append((p, out, os.path.exists(out)))
    return found


def load_model(name):
    from faster_whisper import WhisperModel
    import numpy as np
    try:
        import ctranslate2
        if ctranslate2.get_cuda_device_count() > 0:
            print(f'GPU로 "{name}" 모델을 준비합니다 (처음 한 번 몇 분 걸립니다)…')
            m = WhisperModel(name, device='cuda', compute_type='float16')
            list(m.transcribe(np.zeros(16000, np.float32), language='ko')[0])  # GPU가 실제로 되는지 확인
            return m, 'GPU'
    except Exception as e:
        print('GPU를 쓸 수 없어 일반 처리로 바꿉니다:', str(e)[:150])
    if name.startswith('large') or name == 'medium':
        print(f'GPU 없이 "{name}" 모델은 너무 느려서 "small" 모델로 바꿉니다.')
        print('※ 더 정확하게 하려면: 메뉴 [런타임] → [런타임 유형 변경] → "T4 GPU" 선택 후 다시 실행하세요.')
        name = 'small'
    print(f'일반 처리로 "{name}" 모델을 준비합니다 (녹음 길이만큼 이상 걸릴 수 있습니다)…')
    return WhisperModel(name, device='cpu', compute_type='int8'), 'CPU'


def read_audio(path):
    # ffmpeg로 16kHz 모노 소리로 바꿔 읽습니다 (대부분의 녹음 형식 지원).
    import subprocess, numpy as np
    r = subprocess.run(['ffmpeg', '-nostdin', '-loglevel', 'error', '-i', path,
                        '-f', 's16le', '-ac', '1', '-ar', '16000', '-'],
                       capture_output=True)
    if r.returncode != 0:
        raise RuntimeError('녹음 파일을 읽지 못했습니다: ' + r.stderr.decode('utf-8', 'ignore')[-200:])
    return np.frombuffer(r.stdout, np.int16).astype(np.float32) / 32768.0


def transcribe(model, path, out):
    t0 = time.time()
    audio = read_audio(path)
    segs, info = model.transcribe(audio, language='ko', vad_filter=True, beam_size=5,
                                  condition_on_previous_text=False)
    total = info.duration or 1
    lines, last = [], -1
    tmp = out + '.작업중'
    for s in segs:
        text = s.text.strip()
        if not text:
            continue
        lines.append(f'[{hms(s.start)}] {text}')
        pct = int(s.end / total * 100)
        if pct // 5 != last // 5:
            last = pct
            print(f'   {pct:3d}%  ({hms(s.end)} / {hms(total)})', flush=True)
    name = os.path.basename(path)
    head = f'{os.path.splitext(name)[0]} 변환본\n원본: {name}\n길이: {hms(total)}\n\n'
    with open(tmp, 'w', encoding='utf-8') as f:
        f.write(head + '\n'.join(lines) + '\n')
    os.replace(tmp, out)
    return total, time.time() - t0


def find_folders(drive, name):
    if not name:
        return [drive]
    hits = []
    for d, dirs, _ in os.walk(drive):
        dirs[:] = [x for x in dirs if not x.startswith('.')]
        if os.path.basename(d) == name:
            hits.append(d)
            dirs[:] = []
    return hits


def run(drive, folder_name, model_name, redo=False):
    folder_name = (folder_name or '').strip().strip('/')
    roots = find_folders(drive, folder_name)
    if not roots:
        print(f'내 드라이브에서 "{folder_name}" 폴더를 찾지 못했습니다.')
        print('위의 "녹음_폴더" 칸에 폴더 이름을 정확히 적었는지 확인해 주세요. (비워 두면 내 드라이브 전체에서 찾습니다)')
        return
    items = []
    for r in roots:
        print('찾는 폴더:', os.path.relpath(r, os.path.dirname(drive)))
        items += find_audio(r)
    root = os.path.dirname(drive)
    todo = [x for x in items if redo or not x[2]]
    print(f'녹음 파일 {len(items)}개를 찾았습니다. 이 중 새로 변환할 파일: {len(todo)}개\n')
    for p, out, done in items:
        if done and not redo:
            print('  (이미 변환됨, 건너뜀)', os.path.relpath(p, root))
    if not todo:
        print('\n새로 변환할 녹음이 없습니다. 드라이브에 녹음을 올린 뒤 다시 실행해 주세요.')
        return
    model, dev = load_model(model_name)
    ok = 0
    for i, (p, out, _) in enumerate(todo, 1):
        print(f'\n[{i}/{len(todo)}] {os.path.relpath(p, root)}')
        try:
            dur, took = transcribe(model, p, out)
            ok += 1
            print(f'   완료: 녹음 {hms(dur)} → {took / 60:.1f}분 걸림')
            print(f'   저장: {os.path.relpath(out, root)}')
        except Exception as e:
            print('   이 파일은 변환하지 못했습니다:', str(e)[:200])
    print(f'\n모두 끝났습니다. {ok}개 파일의 변환본을 각 녹음과 같은 폴더에 저장했습니다.')


if __name__ == '__main__':
    run(sys.argv[1], sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else 'small')
