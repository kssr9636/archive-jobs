/**
 * 일상사진 정리 업로더 (Google Apps Script)
 *
 * 휴대폰에서 직접 고른 사진만 업로드하면
 * 구글 드라이브 "일상사진/2026년/11월" 같은 폴더에 자동으로 정리합니다.
 */

// 드라이브 최상위에 만들어질 폴더 이름입니다. 원하시면 바꾸셔도 됩니다.
const ROOT_FOLDER_NAME = '일상사진';

// 웹 앱 화면(index.html)을 보여 줍니다.
function doGet() {
  return HtmlService.createHtmlOutputFromFile('index')
    .setTitle('사진 정리 업로드')
    .addMetaTag('viewport', 'width=device-width, initial-scale=1');
}

// 같은 이름의 폴더가 있으면 그대로 쓰고, 없으면 새로 만듭니다.
function getOrCreateFolder_(parent, name) {
  const folders = parent.getFoldersByName(name);
  return folders.hasNext() ? folders.next() : parent.createFolder(name);
}

/**
 * 사진 한 장을 받아 연도/월 폴더에 저장합니다.
 * data = { name, mimeType, base64, year, month }
 */
function uploadPhoto(data) {
  const year = parseInt(data.year, 10);
  const month = parseInt(data.month, 10);
  if (!(year >= 1990 && year <= 2100) || !(month >= 1 && month <= 12)) {
    throw new Error('날짜를 알 수 없는 사진입니다: ' + data.name);
  }
  if (!/^image\//.test(data.mimeType)) {
    throw new Error('사진 파일만 올릴 수 있습니다: ' + data.name);
  }

  const yearName = year + '년';
  const monthName = ('0' + month).slice(-2) + '월';
  const path = ROOT_FOLDER_NAME + '/' + yearName + '/' + monthName;

  // 여러 장을 연달아 올릴 때 같은 폴더가 두 번 만들어지지 않도록 잠급니다.
  const lock = LockService.getUserLock();
  lock.waitLock(30000);
  try {
    const root = getOrCreateFolder_(DriveApp.getRootFolder(), ROOT_FOLDER_NAME);
    const yearFolder = getOrCreateFolder_(root, yearName);
    const monthFolder = getOrCreateFolder_(yearFolder, monthName);

    // 같은 이름의 사진이 이미 있으면 다시 올리지 않습니다(중복 방지).
    if (monthFolder.getFilesByName(data.name).hasNext()) {
      return { status: 'skip', path: path };
    }

    const blob = Utilities.newBlob(
      Utilities.base64Decode(data.base64), data.mimeType, data.name);
    monthFolder.createFile(blob);
    return { status: 'ok', path: path };
  } finally {
    lock.releaseLock();
  }
}
