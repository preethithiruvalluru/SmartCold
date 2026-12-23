import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import ChatPanel from './ChatPanel.jsx';
import Icon from '../components/Icon.jsx';

/** The round button at the bottom right of every page. It opens the chat window. */
export default function ChatWidget() {
  const [open, setOpen] = useState(false);
  const button = useRef(null);

  function close() {
    setOpen(false);
    setTimeout(() => button.current?.focus());
  }

  useEffect(() => {
    if (!open) return undefined;
    const onKey = (e) => e.key === 'Escape' && close();
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open]);

  if (!open) {
    return (
      <button type="button" ref={button} className="chat-button" onClick={() => setOpen(true)} aria-label="Open the AI assistant">
        <Icon name="chat" size={26} />
      </button>
    );
  }
  return (
    <section className="chat-window" role="dialog" aria-label="SmartCold assistant">
      <header>
        <Icon name="snow" /><strong>SmartCold assistant</strong>
        <Link to="/chatbot" aria-label="Open as a page" title="Open as a page" onClick={() => setOpen(false)}><Icon name="expand" size={18} /></Link>
        <button type="button" onClick={close} aria-label="Close the assistant" title="Close"><Icon name="close" size={18} /></button>
      </header>
      <ChatPanel autoFocus />
    </section>
  );
}
