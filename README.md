# Bitcoin Tracer (Android)

비트코인 차트 분석, **Dangun Chart** 기반 실시간 패턴·오더플로우·투명 시그널 분석, 그리고 **안드로이드 홈 화면 위젯 지속 모니터링**을 제공하는 네이티브 Android 앱입니다.

## 스마트폰 APK 다운로드 & 설치

1. GitHub 저장소의 **[Releases](https://github.com/kbwook/coin-chart/releases)** 페이지로 이동합니다.
2. 최신 릴리즈의 **Assets**에서 `BitcoinTracer-v*.apk` 파일을 스마트폰으로 다운로드합니다.
3. APK 파일을 실행하여 설치합니다. (최초 설치 시 *"출처를 알 수 없는 앱 설치"* 허용 필요)
4. 홈 화면을 길게 눌러 **위젯 → Bitcoin Tracer**에서 원하는 위젯(2×1 시세, 4×2 미니차트·패턴, 4×3 의사결정 대시보드)을 배치합니다.

## 새 버전 APK 릴리즈 배포 방법

태그(`v*`)를 푸시하면 GitHub Actions([android-release.yml](.github/workflows/android-release.yml))가 자동으로 단위 테스트 실행 → APK 빌드 → GitHub Releases 게시까지 수행합니다.

```bash
git tag v1.0.1
git push origin v1.0.1
```

## 모듈 구조

- `:domain:model` — 거래소, 캔들, 오더북, 패턴, Dangun 시그널, 드로잉·알림·일지 도메인 모델
- `:domain:analysis` — 기술적 지표 15종+, 풋프린트/CVD 다이버전스, 패턴 스캐너, Dangun 투명 시그널 엔진 (JUnit5 테스트 포함)
- `:core:network` — Upbit / Binance / OKX 공개 REST & WebSocket 클라이언트, 김치프리미엄·공포탐욕·펀딩비 API
- `:core:database` — Room DB & DataStore Preferences
- `:core:designsystem` — 트레이딩 다크/라이트 테마 및 가격 포맷터
- `:app` — Compose Canvas 차트 엔진, Dangun 분석 화면, 시장·투자일지, 스마트 알림, Jetpack Glance 위젯 3종 및 Foreground 실시간 모니터링 서비스
