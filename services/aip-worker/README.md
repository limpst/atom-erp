# services/aip-worker — AIP 워커(FastAPI)

## 배경
- ERP 의 aip 모듈(Kotlin)이 AI 일을 이 워커에 맡긴다. 워커는 `/internal/v1/*` 만 연다.
- 모든 요청은 ERP 의 HMAC 서명이 맞아야 처리한다(보안 검토 AIP-06, `auth.py`). health 만 예외다.
- 균열 점수 · 소견 · 측정 · 검색 · 보고서 초안 · 검토는 저장소 루트 `README.md` 의 "Python 워커" 절에 있다.
- 이 문서는 2026-12-03 에 더한 **드론 영상 프레임 추출(FRAME_EXTRACT)** 을 적는다.

## 현황
- 끝난 것: `POST /internal/v1/video/frames` 실제 구현(ffmpeg · ffprobe), 텔레메트리(DJI SRT · mp4 위치 태그), 시험.
- 남은 것: 실제 드론 영상(DJI 기종별 SRT · 새 기종의 `djmd` 데이터 트랙)으로 확인. 새 기종의 바이너리 텔레메트리는 아직 읽지 않는다(`telemetry: NONE` → ERP 가 비행 기록으로 보간).

## 용어 정리
| 용어 | 쉬운 뜻 | 어떻게 읽나 |
|---|---|---|
| FRAME_EXTRACT | 영상에서 사진(프레임)을 뽑는 aip Job | 프레임 익스트랙트 |
| ffmpeg · ffprobe | 영상을 읽고 자르는 도구 · 영상 정보를 읽는 도구 | 에프에프엠펙 · 에프에프프로브 |
| INTERVAL 모드 | `everyMs` 칸마다 그 칸의 첫 프레임을 고른다 | 인터벌 |
| SCENE 모드 | 화면이 크게 바뀐 프레임을 고른다(`sceneThreshold`, 최소 간격 `everyMs`) | 씬 |
| pts | 프레임이 영상 안에서 보이는 시각. 응답 `tMs` 는 실제 디코딩한 프레임의 pts 다 | 피티에스 |
| SRT 텔레메트리 | DJI 영상 자막 트랙에 적힌 위도 · 경도 · 고도 · 기체 시계 | 에스알티 |
| ISO 6709 | mp4 위치 태그 형식. 예 `+37.5035+127.0035+045.000/` | 아이에스오 육칠공구 |

## 결론
- 영상 본문은 요청에 없다. 워커가 저장소에서 **읽기 전용**으로 내려받고 크기 · sha256 · `ftyp` 를 확인한다.
- 422 = 다시 해도 같은 결과(ERP 가 Job 실패로 닫음). 503 = 일시 장애(ERP 가 백오프 재시도).
- 악성 영상에 대비해 ffmpeg 를 좁게 연다: 파일 프로토콜만, mov/mp4 데무서만, 시간 · 메모리 · 파일 크기 · CPU 상한, 비밀 없는 자식 환경.

## 근거 — 프레임 추출

### 계약
- 정본: `modules/aip/contract/frame-extract.openapi.json`(1.1.0). 워커 FastAPI 모델(`schemas.py` 의 `FrameExtractRequest` 등)은 `contract/openapi.json` 에 기록된다.
- `tests/test_video_api.py` 가 실제 응답을 정본 스키마로 검증하고, 모델 필드 이름 · 필수 여부가 정본과 같은지 본다.
- 1.1.0 에서 더한 선택 필드: 요청 `mode` · `sceneThreshold`, 응답 `video.telemetry = MP4_META` · `video.recordedAt` · `frames[].telemetryTime`.

### 처리 순서(`atomeng_aip/video/frames.py`)
1. 버킷 허용 목록(`ATOM_AIP_VIDEO_BUCKETS`, 기본 `field-original`) · 객체 키 형식(영문 · 숫자 · `/._-`, `..` 금지).
2. 임시 폴더(권한 700, 요청 끝나면 삭제)에 내려받기 — 크기가 `sizeBytes` 를 넘으면 즉시 멈춘다.
3. 크기 · sha256 · `ftyp` 확인 → ffprobe(코덱 허용 목록 · 해상도 · 길이 상한).
4. ffmpeg `select` 필터 → JPEG(`maxWidth` 보다 넓으면 비율 유지 축소, 원본보다 키우지 않음) → `showinfo` 로 실제 pts.
5. 텔레메트리: SRT 자막 트랙 → 프레임 시각을 덮는 자막 블록(없으면 1초 안의 가장 가까운 블록). 고도는 `rel_alt` → `altitude` → `BAROMETER` → `abs_alt` 순서.
   SRT 가 없고 mp4 위치 태그만 있으면 녹화 시작 1초 안의 프레임에만 `gps` 를 붙인다. 그 뒤는 ERP 가 비행 기록으로 보간한다.

### 오류 코드
| 코드 | HTTP | 뜻 |
|---|---|---|
| AIP-422-010 · 011 | 422 | 허용 밖 버킷 · 객체 키 형식 오류 |
| AIP-422-012 · 013 · 014 | 422 | 크기 불일치 · sha256 불일치 · mp4/mov 아님(`ftyp` 없음) |
| AIP-422-015 · 016 | 422 | 디코딩 실패 · 상한 초과(코덱 · 해상도 · 길이 · 메모리 · 프레임 15 MB) |
| AIP-422-017 · 018 | 422 | 응답 크기 상한 초과 · 객체 없음(404) |
| AIP-503-010 · 011 | 503 | 저장소 미설정 · 설정 오류 / 저장소 응답 · 연결 실패(403 포함) |
| AIP-503-012 · 013 · 014 · 015 | 503 | ffmpeg 없음 · 시간 초과 · 워커 바쁨 · 임시 디스크 부족 |

### 설정(환경변수)
| 변수 | 기본 | 뜻 |
|---|---|---|
| `ATOM_AIP_VIDEO_STORE` | (없음 → 503) | `s3` 또는 `local` |
| `ATOM_AIP_VIDEO_S3_ENDPOINT` · `_REGION` · `_BUCKET_PREFIX` | — · `us-east-1` · 빈칸 | 증거 저장소 주소(https). 실제 버킷 = 접두어 + 논리 버킷(ERP `ATOM_EVIDENCE_S3_BUCKET_PREFIX` 와 같게) |
| `ATOM_AIP_VIDEO_S3_ACCESS_KEY` · `_SECRET_KEY` · `_SESSION_TOKEN` | — | **읽기 전용** 자격(`s3:GetObject`, `field-original` 만). 로그 · 응답 · ffmpeg 자식 환경에 넘기지 않는다 |
| `ATOM_AIP_VIDEO_LOCAL_ROOT` | — | `local` 일 때 `<root>/<버킷>/<키>`(시험 · 개발) |
| `ATOM_AIP_FFMPEG` · `ATOM_AIP_FFPROBE` | PATH | 실행 파일 경로 |
| `ATOM_AIP_FFMPEG_TIMEOUT_SEC` | 300 | 명령 1개 시간 상한(넘으면 프로세스 그룹 종료 → 503) |
| `ATOM_AIP_FFMPEG_MAX_MEM_MB` · `_THREADS` · `_CONCURRENCY` · `_QUEUE_SEC` | 2048 · 2 · 1 · 30 | 메모리(RLIMIT_AS) · 스레드 · 동시 처리 수 · 자리 기다리는 시간 |
| `ATOM_AIP_VIDEO_MAX_BYTES` · `_MAX_DURATION_SEC` · `_MAX_PIXELS` · `_CODECS` | 1 GiB · 14400 · 7680×4320 · h264,hevc,mpeg4,av1,vp9,prores,mjpeg | 입력 상한 |
| `ATOM_AIP_FRAMES_MAX_TOTAL_BYTES` | 256 MiB | 응답(base64 합) 상한 |
| `ATOM_AIP_TMPDIR` | 시스템 임시 폴더 | 내려받기 · 프레임 임시 폴더 위치 |

### 시험
- `uv run pytest tests/test_video_telemetry.py tests/test_video_store.py tests/test_video_api.py`
- 합성 영상은 시험 중에 ffmpeg(lavfi `testsrc2` · `color`)로 만든다. ffmpeg · ffprobe 가 없으면 `test_video_api.py` 는 건너뛴다.
- S3 대역은 시험 안의 127.0.0.1 HTTP 서버다. 외부 네트워크를 부르지 않는다.
- 실측(2026-12-03, ffmpeg 6.1.1): 메모리 상한 2 GB 에서 OpenBLAS 가 스레드를 못 만들면 ffprobe 가 끝나지 않았다. 자식 환경에 `OPENBLAS_NUM_THREADS=1` 을 넣어 막았다.

## 한 줄 요약
워커가 저장소에서 드론 영상을 읽기 전용으로 받아 해시를 확인하고, 좁게 연 ffmpeg 로 간격 · 장면 변화 프레임과 SRT 위치를 뽑아 ERP 계약 그대로 돌려준다.
