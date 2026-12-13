import React, { useEffect, useRef, useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { Eye, Heart, MessageCircle, Send } from 'lucide-react';
import { API, tokenStorage } from '../api/auth';

// 게시글 상세 (본문·좋아요 토글·댓글)
const PostDetail = () => {
  const { id } = useParams();
  const navigate = useNavigate();

  const [post, setPost]               = useState(null);
  const [loading, setLoading]         = useState(true);
  const [comments, setComments]       = useState([]);
  const [commentInput, setCommentInput] = useState('');
  const [liked, setLiked]             = useState(false);
  const [likeBusy, setLikeBusy]       = useState(false);
  const likeBusyRef  = useRef(false);  // 연타로 요청이 겹치지 않게 막음
  const likeTouched  = useRef(false);  // 사용자가 이미 눌렀으면 늦게 온 초기 상태 응답은 무시
  const currentId    = useRef(id);     // 다른 글로 이동한 뒤 도착한 응답은 무시

  useEffect(() => {
    let cancelled = false;
    currentId.current = id;
    likeTouched.current = false;
    setLiked(false);
    setLoading(true); // 다른 글로 이동하면 이전 글 내용 대신 로딩 표시
    const fetchData = async () => {
      try {
        const [postRes, commentRes] = await Promise.all([
          API.get(`/api/community/posts/${id}`),
          API.get(`/api/community/posts/${id}/comments`),
        ]);
        if (cancelled) return; // 이미 다른 글로 이동했으면 이전 글 응답은 버림
        setPost(postRes.data);
        setComments(commentRes.data);
        // 로그인 상태면 내가 이미 좋아요를 눌렀는지 불러옴 (실패해도 게시글은 그대로 보여 줌)
        if (tokenStorage.getAccess()) {
          API.get(`/api/community/posts/${id}/like`)
            .then((res) => {
              if (!cancelled && !likeTouched.current) setLiked(Boolean(res.data.liked));
            })
            .catch(() => {});
        }
      } catch (err) {
        if (cancelled) return;
        console.error('데이터 로드 실패:', err);
        alert('데이터를 불러올 수 없습니다.');
        navigate('/posts');
      } finally {
        if (!cancelled) setLoading(false);
      }
    };
    if (id) fetchData();
    return () => { cancelled = true; };
  }, [id, navigate]);

  const handleLike = async () => {
    if (likeBusyRef.current) return;
    likeBusyRef.current = true;
    likeTouched.current = true;
    setLikeBusy(true);
    const postId = id;
    try {
      const res = await API.post(`/api/community/posts/${postId}/like`);
      if (currentId.current !== postId) return;
      setPost((prev) => ({ ...prev, likeCnt: res.data.likeCnt }));
      setLiked(res.data.liked);
    } catch {
      alert('좋아요 처리에 실패했습니다.');
    } finally {
      likeBusyRef.current = false;
      setLikeBusy(false);
    }
  };

  const handleCommentSubmit = async (e) => {
    e.preventDefault();
    if (!commentInput.trim()) return;
    try {
      const res = await API.post(`/api/community/posts/${id}/comments`, { cont: commentInput });
      setComments([...comments, res.data]);
      setCommentInput('');
    } catch {
      alert('댓글 등록에 실패했습니다.');
    }
  };

  if (loading) return <div className="loading-state">로딩 중...</div>;
  if (!post)   return <div className="empty-state">게시글을 찾을 수 없습니다.</div>;

  return (
    <div className="page">
      <div className="shell detail-layout">
        <button className="secondary-button compact" type="button" onClick={() => navigate('/posts')} style={{ marginBottom: 24 }}>
          ← 목록으로
        </button>

        <div className="tool-panel" style={{ marginBottom: 20 }}>
          <div className="detail-header">
            <h1>{post.postNm}</h1>
            <div className="detail-meta">
              <span>작성자 ID: {post.userId}</span>
              <span>{post.crtrDt ? new Date(post.crtrDt).toLocaleString() : '—'}</span>
            </div>
          </div>
          <div className="detail-body">{post.cont}</div>
          {post.imgUrl && (
            <div style={{ marginBottom: 24, textAlign: 'center' }}>
              <img src={post.imgUrl} alt="첨부 이미지" style={{ maxWidth: '100%', borderRadius: 8 }} />
            </div>
          )}
          <div className="detail-actions">
            <button className={`like-button${liked ? ' liked' : ''}`} type="button" onClick={handleLike} aria-pressed={liked} disabled={likeBusy}>
              <Heart size={16} fill={liked ? 'currentColor' : 'none'} /> 좋아요 {post.likeCnt || 0}
            </button>
            <span style={{ display: 'flex', alignItems: 'center', gap: 6, fontSize: '.85rem', color: 'var(--muted)' }}>
              <Eye size={15} /> 조회 {post.viewCnt || 0}
            </span>
          </div>
        </div>

        <div className="tool-panel">
          <div className="panel-title">
            <MessageCircle size={20} />
            <h2>댓글 ({comments.length})</h2>
          </div>
          <form className="comment-input-row" onSubmit={handleCommentSubmit}>
            <input className="form-control" type="text" value={commentInput}
              onChange={(e) => setCommentInput(e.target.value)} placeholder="따뜻한 댓글을 남겨주세요." />
            <button className="primary-button" type="submit"><Send size={16} /> 등록</button>
          </form>
          <div>
            {comments.length === 0 ? (
              <p className="empty-comments">첫 번째 댓글을 남겨보세요!</p>
            ) : (
              comments.map((comment) => (
                <div key={comment.cmetId} className="comment-item">
                  <p className="comment-author">사용자 {comment.userId}</p>
                  <p className="comment-body">{comment.cont}</p>
                  <p className="comment-date">{new Date(comment.crtrDt).toLocaleString()}</p>
                </div>
              ))
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default PostDetail;
