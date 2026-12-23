import { createContext, useContext, useEffect, useMemo, useState } from 'react';
import { api } from '../services/api.js';

const ChatContext = createContext(null);
export const useChat = () => useContext(ChatContext);

export const MODES = {
  GENERAL: {
    name: 'General', text: 'Explains cold chains, sensors and this website.',
    questions: ['What is a cold chain?', 'How does the automatic cooling work?', 'Which storage limits are configured?', 'What happens when the internet fails?'],
  },
  MONITORING: {
    name: 'Monitoring', text: 'Answers with the live data of your units and shipments.',
    questions: ['How are my storage units now?', 'Which shipments have a high spoilage risk?', 'Give me a summary of today', 'What was the highest temperature this week?', 'Does a cooling unit need maintenance?'],
  },
  EMERGENCY: {
    name: 'Emergency', text: 'Short steps for the current problem.',
    questions: ['What must I do now?', 'The temperature is rising', 'The cooling does not work', 'The power is out', 'A sensor does not respond', 'The door is open'],
  },
};

/** One conversation for the small window and the chatbot page. */
export function ChatProvider({ children }) {
  const [conversationId, setConversationId] = useState(null);
  const [messages, setMessages] = useState([]);
  const [mode, setMode] = useState('MONITORING');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  // Continue the last conversation after the page was loaded again
  useEffect(() => {
    let stopped = false;
    api.get('/chat').then((saved) => {
      if (stopped || !saved.conversationId) return;
      setConversationId((id) => id || saved.conversationId);
      setMessages((now) => (now.length ? now : saved.messages.map((m) => ({
        fromUser: m.sender === 'USER', text: m.message, time: m.createdAt,
      }))));
    }).catch(() => {});       // Not important: a new conversation starts
    return () => { stopped = true; };
  }, []);

  const value = useMemo(() => {
    /** Returns true when there is an answer. */
    async function ask(text) {
      const question = text.trim();
      if (!question || busy) return false;
      setBusy(true);
      setError('');
      setMessages((now) => [...now, { fromUser: true, text: question, time: new Date().toISOString() }]);
      try {
        const reply = await api.post('/chat', { conversationId, mode, message: question });
        setConversationId(reply.conversationId);
        setMessages((now) => [...now, { fromUser: false, text: reply.reply, time: reply.createdAt, notice: reply.notice }]);
        return true;
      } catch (e) {
        setError(e.message);
        setMessages((now) => now.slice(0, -1));     // the question goes back into the text field
        return false;
      } finally {
        setBusy(false);
      }
    }

    async function clear() {
      setError('');
      try {
        if (conversationId) await api.delete(`/chat/${conversationId}`);
        setConversationId(null);
        setMessages([]);
      } catch (e) {
        setError(e.message);
      }
    }

    return { messages, mode, setMode, busy, error, ask, clear };
  }, [conversationId, messages, mode, busy, error]);

  return <ChatContext.Provider value={value}>{children}</ChatContext.Provider>;
}
