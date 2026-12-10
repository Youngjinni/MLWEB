import { tokenStorage } from '../api/auth';

// JWT payload는 base64url이라 atob 전에 표준 base64로 바꾸고, 한글 클레임이 깨지지 않게 UTF-8로 읽습니다.
const decodePayload = (token) => {
  const base64 = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
  const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
  const bytes = Uint8Array.from(atob(padded), (c) => c.charCodeAt(0));
  return JSON.parse(new TextDecoder().decode(bytes));
};

export const isSubscribedUser = () => {
  try {
    const token = tokenStorage.getAccess();
    return !!token && decodePayload(token).subscYn === 1;
  } catch {
    return false;
  }
};
