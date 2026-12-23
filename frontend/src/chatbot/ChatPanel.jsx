import { useEffect, useRef, useState } from 'react';
import { Alert, Button, Form } from 'react-bootstrap';
import { MODES, useChat } from './chat.jsx';
import ChatText from './ChatText.jsx';
import Icon from '../components/Icon.jsx';
import { formatTime } from '../services/format.js';

function Message({ message }) {
  return (
    <div className={`bubble ${message.fromUser ? 'mine' : ''}`}>
      <span className="visually-hidden">{message.fromUser ? 'You' : 'Assistant'}: </span>
      {message.notice && (
        <div className="bubble-notice">
          <strong>No AI answer.</strong> {message.notice} These are the live values from the database:
        </div>
      )}
      {message.fromUser ? <p>{message.text}</p> : <ChatText text={message.text} />}
      <small>{formatTime(message.time)}</small>
    </div>
  );
}

/** Mode buttons, messages, suggested questions and the text field. */
export default function ChatPanel({ autoFocus }) {
  const { messages, mode, setMode, busy, error, ask, clear } = useChat();
  const [text, setText] = useState('');
  const list = useRef(null);
  const field = useRef(null);

  useEffect(() => {
    if (autoFocus) field.current?.focus();
  }, [autoFocus]);

  // Show the newest message. A long answer starts at its first line.
  useEffect(() => {
    const box = list.current;
    const answer = !busy && !error && messages.at(-1)?.fromUser === false && box.lastElementChild;
    box.scrollTo({ top: answer ? answer.offsetTop - box.offsetTop - 12 : box.scrollHeight });
  }, [messages, busy, error]);

  async function send(question) {
    setText('');
    if (!(await ask(question))) setText(question);
    field.current?.focus();
  }

  function onKeyDown(event) {
    // Enter sends, Shift + Enter makes a new line. isComposing: typing in Hindi, Telugu, Chinese, ...
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      if (text.trim() && !busy) send(text);
    }
  }

  return (
    <div className={`chat mode-${mode}`}>
      <div className="chat-modes" role="group" aria-label="Kind of help">
        {Object.entries(MODES).map(([key, m]) => (
          <button key={key} type="button" aria-pressed={mode === key} onClick={() => setMode(key)}>{m.name}</button>
        ))}
      </div>

      <div className="chat-messages" ref={list} role="log" aria-live="polite" aria-label="Messages" tabIndex={0}>
        {messages.length === 0 && (
          <div className="chat-empty">
            <Icon name="chat" size={28} />
            <strong>{MODES[mode].name} assistant</strong>
            <span>{MODES[mode].text}</span>
          </div>
        )}
        {messages.map((m, i) => <Message key={i} message={m} />)}
        {busy && <div className="bubble typing" role="status" aria-label="The assistant is writing"><i /><i /><i /></div>}
        {error && <Alert variant="danger" className="m-0 py-2">{error}</Alert>}
      </div>

      <div className="chat-suggestions" aria-label="Suggested questions">
        {MODES[mode].questions.map((q) => (
          <button key={q} type="button" disabled={busy} onClick={() => send(q)}>{q}</button>
        ))}
      </div>

      <form className="chat-input" onSubmit={(e) => { e.preventDefault(); if (text.trim() && !busy) send(text); }}>
        <Form.Control as="textarea" rows={1} ref={field} value={text} maxLength={1000} placeholder="Ask a question"
          aria-label="Your question" onChange={(e) => setText(e.target.value)} onKeyDown={onKeyDown} />
        <Button type="submit" disabled={busy || !text.trim()} aria-label="Send"><Icon name="send" size={18} /></Button>
      </form>
      <div className="chat-foot">
        <span>The assistant can make mistakes. It only reads data and cannot switch the cooling.</span>
        {messages.length > 0 && <button type="button" onClick={clear} disabled={busy}>Clear chat</button>}
      </div>
    </div>
  );
}
