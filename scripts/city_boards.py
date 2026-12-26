"""통근 가능한 시·구청 홈페이지의 채용·고시공고 게시판을 읽습니다.

사이트마다 게시판 모양이 달라서, 각 사이트의
  - 목록 주소 (page 자리에 쪽 번호)
  - 제목 링크에서 상세 주소를 만드는 규칙
만 따로 적어 두고, 읽는 방법은 하나로 같이 씁니다.
"""

import html
import re
import time
from urllib.parse import urljoin

import requests

UA = {"User-Agent": "Mozilla/5.0 (archive-jobs; personal job search)"}
PAGES = 3  # 게시판마다 몇 쪽까지 볼지

# 공고번호 칸("서울특별시 ○○구 공고 제2026-123호")은 제목이 아니므로 건너뜁니다.
GOSI_NO = r"공고\s*제\s*\d{4}\s*-\s*\d+\s*호$"

# 서울 자치구 새올 전자민원(eminwon) 고시공고 시스템의 채용공고 목록·상세 주소
EMINWON_LIST = ("jndinm=OfrNotAncmtEJB&context=NTIS&method=selectListOfrNotAncmt&methodnm=selectListOfrNotAncmtHomepage"
                "&not_ancmt_se_code=05&homepage_pbs_yn=Y&subCheck=Y&ofr_pageSize=10&initValue=Y&countYn=Y&list_gubun=A")
EMINWON_VIEW = ("jndinm=OfrNotAncmtEJB&context=NTIS&method=selectOfrNotAncmt&methodnm=selectOfrNotAncmtRegst"
                "&homepage_pbs_yn=Y&subCheck=Y&not_ancmt_se_code=05")

# name, region, 목록 주소, (onclick/javascript 안의 번호 → 상세 주소) 규칙
BOARDS = [
    {
        "name": "고양시청", "region": "경기 고양",
        "list": "https://www.goyang.go.kr/www/user/bbs/BD_selectBbsList.do?q_bbsCode=1082&q_currPage={page}",
        "id_re": r"fnView\('\d+','(\d+)'",
        "view": "https://www.goyang.go.kr/www/user/bbs/BD_selectBbs.do?q_bbsCode=1082&q_bbscttSn={id}",
    },
    {
        "name": "파주시청", "region": "경기 파주",
        "list": "https://www.paju.go.kr/user/board/BD_board.list.do?bbsCd=1022&q_ctgCd=4064&q_currPage={page}",
        "id_re": r"jsView\('\d+',\s*'(\d+)'",
        "view": "https://www.paju.go.kr/user/board/BD_board.view.do?seq={id}&bbsCd=1022&q_ctgCd=4064",
    },
    {
        "name": "김포시청", "region": "경기 김포",
        "list": "https://www.gimpo.go.kr/portal/selectBbsNttList.do?bbsNo=288&key=1007&pageIndex={page}",
    },
    {
        "name": "종로구청", "region": "서울 종로구",
        "list": "https://www.jongno.go.kr/portal/bbs/selectBoardList.do?bbsId=BBSMSTR_000000000026"
                "&menuId=400510&menuNo=400510&pageIndex={page}",
        "id_re": r"viewMove\('(\d+)'\)",
        "view": "https://www.jongno.go.kr/portal/bbs/selectBoardArticle.do?bbsId=BBSMSTR_000000000026"
                "&menuId=400510&menuNo=400510&nttId={id}",
    },
    {
        "name": "강서구청", "region": "서울 강서구",
        "list": "https://www.gangseo.seoul.kr/gs040302?curPage={page}",
    },
    {
        "name": "마포구청", "region": "서울 마포구",  # 고시공고(채용 공고 포함)
        "list": "https://www.mapo.go.kr/site/main/nPortal/list?cp={page}",
    },
    {
        "name": "서대문구청", "region": "서울 서대문구",  # 고시공고(채용 공고 포함)
        "list": "https://www.sdm.go.kr/news/notice/notice.do?cp={page}",
        "id_re": r"goView\('(\d+)'\)",
        "view": "https://www.sdm.go.kr/news/notice/notice.do?mode=view&sdmBoardSeq={id}",
    },
    {
        "name": "광진구청", "region": "서울 광진구", "mode": "anchors", "url_re": r"B0000004/view\.do",
        "list": "https://www.gwangjin.go.kr/portal/bbs/B0000004/list.do?menuNo=200193&pageIndex={page}",
    },
    {
        "name": "중랑구청", "region": "서울 중랑구",
        "list": "https://www.jungnang.go.kr/portal/bbs/list/B0000118.do?menuNo=200476&pageIndex={page}",
    },
    {
        "name": "도봉구청", "region": "서울 도봉구",
        "list": "https://www.dobong.go.kr/Contents.asp?code=10008777&page={page}",
    },
    {
        "name": "노원구청", "region": "서울 노원구",
        "list": "https://www.nowon.kr/www/user/bbs/BD_selectBbsList.do?q_bbsCode=1003&q_estnColumn7=Y&q_currPage={page}",
        "id_re": r"opView\('(\d+)'\)",
        "view": "https://www.nowon.kr/www/user/bbs/BD_selectBbs.do?q_bbsCode=1003&q_estnColumn7=Y&q_bbscttSn={id}",
    },
    {
        "name": "양천구청", "region": "서울 양천구",
        "list": "https://www.yangcheon.go.kr/site/yangcheon/ex/seol/seolCollectRecruitList.do?pageIndex={page}",
        "id_re": r"doSeolContentDeailView\('(\d+)'\)",
        "view": "https://www.yangcheon.go.kr/site/yangcheon/ex/seol/seolContentRecruitDeailView.do?not_ancmt_mgt_no={id}",
        "skip_title": GOSI_NO,
    },
    {
        "name": "관악구청", "region": "서울 관악구",
        "list": "https://www.gwanak.go.kr/site/gwanak/ex/bbsNew/List.do?typeCode=4&pageIndex={page}",
        "id_re": r"doBbsFView\('(\d+)'\)",
        "view": "https://www.gwanak.go.kr/site/gwanak/ex/bbsNew/View.do?typeCode=4&not_ancmt_mgt_no={id}",
    },
    {
        "name": "동대문구청", "region": "서울 동대문구",
        "list": "https://www.ddm.go.kr/www/selectBbsNttList.do?bbsNo=42&key=208&pageIndex={page}",
    },
    {
        "name": "성북구청", "region": "서울 성북구",
        "list": "https://www.sb.go.kr/www/selectEminwonList.do?key=5930&searchCnd=employment&pageIndex={page}",
    },
    {
        "name": "강남구청", "region": "서울 강남구",
        "list": "https://www.gangnam.go.kr/notice/list.do?gubunfield=05&mid=ID05_040202&pgno={page}",
    },
    {
        "name": "송파구청", "region": "서울 송파구",
        "list": "https://www.songpa.go.kr/www/selectBbsNttList.do?bbsNo=94&key=5140&pageIndex={page}",
    },
    {
        "name": "강동구청", "region": "서울 강동구",
        "list": "https://www.gangdong.go.kr/web/newportal/notice/02?cp={page}",
        "skip_title": GOSI_NO,
    },
    {
        "name": "중구청", "region": "서울 중구",
        "list": "https://www.junggu.seoul.kr/content.do?cmsid=15450&page={page}",
    },
    {
        "name": "서초구청", "region": "서울 서초구",  # 새올 전자민원 채용공고(not_ancmt_se_code=05)
        "list": "https://eminwon.seocho.go.kr/emwp/gov/mogaha/ntis/web/ofr/action/OfrAction.do?" + EMINWON_LIST + "&cpage={page}",
        "id_re": r"searchDetail\('(\d+)'\)",
        "view": "https://eminwon.seocho.go.kr/emwp/gov/mogaha/ntis/web/ofr/action/OfrAction.do?" + EMINWON_VIEW + "&not_ancmt_mgt_no={id}",
        "skip_title": GOSI_NO,
    },
    {
        "name": "동작구청", "region": "서울 동작구",  # 새올 전자민원 채용공고(not_ancmt_se_code=05)
        "list": "https://dongjak.eminwon.seoul.kr/emwp/gov/mogaha/ntis/web/ofr/action/OfrAction.do?" + EMINWON_LIST + "&cpage={page}",
        "id_re": r"searchDetail\('(\d+)'\)",
        "view": "https://dongjak.eminwon.seoul.kr/emwp/gov/mogaha/ntis/web/ofr/action/OfrAction.do?" + EMINWON_VIEW + "&not_ancmt_mgt_no={id}",
        "skip_title": GOSI_NO,
    },
    {
        "name": "국가기록원", "region": "",  # 국가기록원·대통령기록관·유네스코 국제기록유산센터 채용 게시판
        "list": "https://www.archives.go.kr/next/newnews/employment1.do?page={page}",
        "watch": ["채용", "모집"], "cats": ["기록물", "관심기관"],
        "exclude": r"청원경찰|미화|경비|운전|조리|시설관리",
    },
    {
        "name": "법원도서관", "region": "경기 고양",  # 공지사항 (관심 기관)
        "list": "https://library.scourt.go.kr/openspace/parti/notice/list?pageIndex={page}",
        "id_re": r'data-seq-no="(\d+)"',
        "view": "https://library.scourt.go.kr/openspace/parti/notice/detail?seqNo={id}",
        # 기록물·사서 단어가 없어도, 이 단어가 들어간 글은 모두 보여줍니다.
        "watch": ["채용", "근로자", "공무직", "임기제", "직원 모집", "인력 모집"],
    },
    {
        "name": "고양시 도서관센터", "region": "경기 고양",  # 모집공고 (관심 기관, 자원봉사 모집은 제외)
        "list": "https://www.goyanglib.or.kr/center/menu/130332/bbs/20005/bbsPostList.do?currentPageNo={page}",
        "id_re": r"fnDetail\('(\d+)'\)",
        "view": "https://www.goyanglib.or.kr/center/menu/130332/bbs/20005/bbsPostDetail.do?postIdx={id}",
        "watch": ["채용", "근로자", "공무직", "임기제", "기간제", "사서 모집", "직원 모집"],
    },
    # ---------------- 출퇴근 가능한 교육·박물관·도서관·기록 기관 (2026-12 추가) ----------------
    # watch가 없는 게시판은 제목에 기록물·사서·박물관 관련 단어가 있는 글만 고릅니다.
    {
        "name": "서울시 채용", "region": "서울",  # 서울기록원·서울역사편찬원·서울역사박물관·서울도서관 등 서울시 기관 채용
        "list": "https://www.seoul.go.kr/news/news_employ.do?bbsNo=166&curPage={page}",
        "id_re": r"fnTbbsView\('(\d+)'",
        "view": "https://www.seoul.go.kr/news/news_employ.do?bbsNo=166&nttNo={id}",
    },
    {
        "name": "은평구립도서관", "region": "서울 은평구",
        "list": "https://www.eplib.or.kr/intro/menu/10041/bbs/20002/bbsPostList.do?currentPageNo={page}",
        "id_re": r"fnDetail\('(\d+)'",
        "view": "https://www.eplib.or.kr/intro/menu/10041/bbs/20002/bbsPostDetail.do?bbsPostIdx={id}",
    },
    {
        "name": "국립어린이청소년도서관", "region": "서울 강남구", "mode": "anchors", "near": "inner",
        "list": "https://www.nlcy.go.kr/NLCY/contents/C40403000000.do?page={page}",
        "id_re": r"fn_goView\('(\d+)'",
        "view": "https://www.nlcy.go.kr/NLCY/contents/C40403000000.do?schM=view&id={id}",
        "watch": ["사서", "기록", "자료"], "cats": ["사서·도서관"], "exclude": r"미화|시설|안전관리|조리|경비|운전|청소|주차|전기|기계|합격자|면접",
    },
    {
        "name": "국립중앙박물관", "region": "",  # 전국 국립박물관(경주·공주 등 포함) 채용
        "list": "https://www.museum.go.kr/MUSEUM/contents/M0701030000.do?catCustomType=post&catId=54&pageIndex={page}",
        "mode": "anchors",
        "watch": ["학예", "자료", "기록", "사서", "유물", "소장품", "연구", "전시", "교육"], "cats": ["박물관·역사관·문학관"], "exclude": r"미화|시설|안전관리|조리|경비|운전|청소|주차|전기|기계|합격자|면접",
    },
    {
        "name": "국립고궁박물관", "region": "서울 종로구",
        "list": "https://www.gogung.go.kr/gogung/bbs/BMSR00022/list.do?gubunCd=B22_003&menuNo=800090&pageIndex={page}",
        "watch": ["학예", "자료", "기록", "사서", "유물", "소장품", "연구", "전시", "교육"], "cats": ["박물관·역사관·문학관"], "exclude": r"미화|시설|안전관리|조리|경비|운전|청소|주차|전기|기계|합격자|면접",
    },
    {
        "name": "연세대 채용", "region": "서울 서대문구", "mode": "anchors", "url_re": r"artclView",
        "list": "https://www.yonsei.ac.kr/sc/212/subview.do?page={page}",
        "title_strip": r"\s*(새글)?\s*(기타|직원|교원)\s*채용\s*$",
    },
    {
        "name": "명지대 채용", "region": "서울 서대문구·경기 용인", "mode": "anchors", "url_re": r"artclView",
        "list": "https://www.mju.ac.kr/bbs/mjukr/141/artclList.do?page={page}",
    },
    {
        "name": "동국대 직원채용", "region": "서울 중구", "mode": "anchors", "near": "inner",
        "list": "https://www.dongguk.edu/article/EMPLHIRE/list?pageIndex={page}",
        "title_re": r'class="tit">(.*?)</p>', "id_re": r"goDetail\((\d+)\)",
        "view": "https://www.dongguk.edu/article/EMPLHIRE/detail/{id}",
    },
    {
        "name": "동국대 기타채용", "region": "서울 중구·경기 고양", "mode": "anchors", "near": "inner",
        "list": "https://www.dongguk.edu/article/ETCHIRE/list?pageIndex={page}",
        "title_re": r'class="tit">(.*?)</p>', "id_re": r"goDetail\((\d+)\)",
        "view": "https://www.dongguk.edu/article/ETCHIRE/detail/{id}",
    },
    {
        "name": "홍익대 채용", "region": "서울 마포구", "mode": "anchors",
        "list": "https://www.hongik.ac.kr/kr/newscenter/notice.do?mode=list&srCategoryId=35&article.offset={offset}",
    },
    {
        "name": "중부대 채용", "region": "경기 고양", "mode": "anchors", "url_re": r"act=view",
        "list": "https://www.joongbu.ac.kr/board.es?mid=a10504070000&bid=0447&nPage={page}",
    },
]

DATE_RE = re.compile(r"(20\d\d)\s*[.\-/년]\s*(\d{1,2})\s*[.\-/월]\s*(\d{1,2})")


def _get(url: str) -> str:
    last = None
    for attempt in range(4):
        try:
            resp = requests.get(url, headers=UA, timeout=30)
            raw = resp.content
            try:
                return raw.decode("utf-8")
            except UnicodeDecodeError:
                return raw.decode("cp949", "ignore")  # 서대문구 등 옛 한글 인코딩
        except requests.RequestException as e:
            last = e
            time.sleep(3 * (attempt + 1))
    raise RuntimeError(f"연결 실패: {last}")


def _text(fragment: str) -> str:
    fragment = re.sub(r"<!--.*?-->", " ", fragment, flags=re.S)
    return re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", fragment))).strip()


HIRE_WORD = re.compile(r"채용|모집|구인")


def parse_anchors(page_html: str, board: dict, base_url: str) -> list[dict]:
    """표(<tr>)가 아닌 목록(ul/li, div 카드 등) 게시판용: 채용·모집이 들어간 긴 링크를 모두 읽습니다."""
    page_html = re.sub(r"<(script|style)[^>]*>.*?</\1>", " ", page_html, flags=re.S | re.I)
    rows, seen = [], set()
    for m in re.finditer(r"<a\b([^>]*)>(.*?)</a>", page_html, re.S | re.I):
        attrs, inner = m.group(1), m.group(2)
        tm = re.search(board["title_re"], inner, re.S) if board.get("title_re") else None
        title = _text(tm.group(1)) if tm else _text(inner)
        title = DATE_RE.split(title)[0] if not tm else title  # 링크 안에 날짜·조회수가 같이 있으면 앞부분만
        title = re.sub(r"^\s*(공지|NEW|새글)\s*", "", re.sub(r"\s*(N|새글|NEW|조회.*)$", "", title)).strip()
        if board.get("title_strip"):
            title = re.sub(board["title_strip"], "", title).strip()
        if len(title) < 10 or not HIRE_WORD.search(title):
            continue
        url = None
        if board.get("id_re"):
            idm = re.search(board["id_re"], attrs)
            if idm:
                url = board["view"].format(id=idm.group(1))
        if not url:
            href = re.search(r'href="([^"]+)"', attrs)
            if href and not href.group(1).startswith(("#", "javascript")):
                url = urljoin(base_url, html.unescape(href.group(1)))
        if not url or url in seen or url.rstrip("/") == base_url.rstrip("/"):
            continue
        if board.get("url_re") and not re.search(board["url_re"], url):
            continue  # 메뉴 링크 등 게시글이 아닌 것은 건너뜀
        seen.add(url)
        # 링크 안에 날짜까지 다 들어 있는 게시판은 링크 안만 봅니다(다음 글 날짜가 섞이지 않게)
        near = _text(inner) if board.get("near") == "inner" else _text(inner + page_html[m.end():m.end() + 500])
        dates = sorted({f"{y}-{int(mo):02d}-{int(d):02d}" for y, mo, d in DATE_RE.findall(near)})
        rows.append({"title": title, "url": url, "posted": dates[0] if dates else None,
                     "end": dates[-1] if len(dates) >= 2 and dates[-1] > dates[0] else None})
    return rows


def parse_list(page_html: str, board: dict, base_url: str) -> list[dict]:
    if board.get("mode") == "anchors":
        return parse_anchors(page_html, board, base_url)
    rows = []
    for row in re.findall(r"<tr\b.*?</tr>", page_html, re.S | re.I):
        # 'skip_title'에 맞는 링크(예: '공고 제2026-123호' 같은 공고번호 칸)는 건너뛰고 제목 링크를 씁니다.
        m = next((a for a in re.finditer(r"<a\b([^>]*)>(.*?)</a>", row, re.S | re.I)
                  if not (board.get("skip_title") and re.search(board["skip_title"], _text(a.group(2))))), None)
        if not m:
            continue
        attrs, title = m.group(1), _text(m.group(2))
        title = re.sub(r"\s*(N|새글|NEW)$", "", title).strip()
        if len(title) < 6:
            continue

        url = None
        if board.get("id_re"):
            idm = re.search(board["id_re"], attrs)
            if idm:
                url = board["view"].format(id=idm.group(1))
        if not url:
            href = re.search(r'href="([^"]+)"', attrs)
            if href and not href.group(1).startswith(("#", "javascript")):
                url = urljoin(base_url, html.unescape(href.group(1)))
        if not url:
            continue

        dates = sorted({f"{y}-{int(mo):02d}-{int(d):02d}" for y, mo, d in DATE_RE.findall(_text(row))})
        rows.append({
            "title": title,
            "url": url,
            "posted": dates[0] if dates else None,
            # 날짜가 둘 이상이면 늦은 날짜를 마감일로 봅니다(접수마감일·게시종료일 칸)
            "end": dates[-1] if len(dates) >= 2 and dates[-1] > dates[0] else None,
        })
    return rows


def fetch_board(board: dict) -> list[dict]:
    found, seen = [], set()
    for page in range(1, PAGES + 1):
        url = board["list"].format(page=page, offset=(page - 1) * 10)
        rows = parse_list(_get(url), board, url)
        new = [r for r in rows if r["url"] not in seen]
        if not new:  # 쪽 번호가 안 먹히면 같은 목록이 반복되므로 멈춥니다
            break
        for r in new:
            seen.add(r["url"])
            found.append(r)
        time.sleep(1)  # 구청 서버에 부담을 주지 않도록 천천히
    return found


# ------------------------------------------------- 상세 페이지에서 마감일 찾기
# 목록에 마감일이 없는 공고는 본문을 열어 '접수기간 … ~ 12. 14.' 같은 문장에서 마감일을 찾습니다.
DEADLINE_KEY = re.compile(r"접\s*수\s*기\s*간|접수\s*일시|접수\s*마감|원서\s*접수|서류\s*접수|모집\s*기간|신청\s*기간|"
                          r"전형\s*일정|제출\s*기한|제출\s*기간|지원\s*기간|공고\s*기간|마\s*감\s*일|마감\s*일시")
_FULL = re.compile(r"(20\d\d)\s*[.\-/년]\s*(\d{1,2})\s*[.\-/월]\s*(\d{1,2})")
_SHORT = re.compile(r"~\s*(?:(20\d\d)\s*[.\-/년]\s*)?(\d{1,2})\s*[.\-/월]\s*(\d{1,2})")


def _valid(y: int, m: int, d: int) -> str | None:
    if 1 <= m <= 12 and 1 <= d <= 31:
        return f"{y:04d}-{m:02d}-{d:02d}"
    return None


def find_deadline(page_html: str, posted: str = "") -> str | None:
    """본문에서 접수 마감일(YYYY-MM-DD)을 찾습니다. 못 찾으면 None."""
    body = re.sub(r"<(script|style)\b.*?</\1>", " ", page_html, flags=re.S | re.I)
    text = _text(body)
    base_year = int(posted[:4]) if posted[:4].isdigit() else time.localtime().tm_year
    best = None
    for k in DEADLINE_KEY.finditer(text):
        seg = text[k.end():k.end() + 120]
        cands = []
        for m in _SHORT.finditer(seg):  # '~ 12. 14.' 또는 '~ 2026. 12. 14.'
            y = int(m.group(1)) if m.group(1) else None
            mo, d = int(m.group(2)), int(m.group(3))
            if y is None:
                first = _FULL.search(seg[:m.start()])
                y = int(first.group(1)) if first else base_year
                if first and mo < int(first.group(2)):
                    y += 1
            v = _valid(y, mo, d)
            if v:
                cands.append(v)
        if not cands:  # '~'가 없으면 기간 문장 안의 가장 늦은 날짜(마감일 하나만 적힌 경우)
            cands = [v for m in _FULL.finditer(seg[:60]) if (v := _valid(int(m.group(1)), int(m.group(2)), int(m.group(3))))]
        for v in cands:
            if posted and v < posted:
                continue
            if best is None or v > best:
                best = v
    return best
