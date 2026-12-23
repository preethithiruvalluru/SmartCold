import { Alert } from 'react-bootstrap';
import ChatPanel from '../chatbot/ChatPanel.jsx';
import { PageHeader, Panel } from '../components/ui.jsx';
import { usePolling } from '../services/usePolling.js';

export default function Chatbot() {
  const { data: status } = usePolling('/chat/status', 30);

  return (
    <>
      <PageHeader title="AI chatbot" text="Ask about your storage units, shipments, alerts and reports, or how a cold chain works." />
      {status?.state === 'NO_KEY' && (
        <Alert variant="warning" className="m-0">
          The backend has no Claude API key, so the chatbot shows only the live values.
          The guide documentation/phase7-chatbot.md explains the setup.
        </Alert>
      )}
      <Panel className="chat-page"><ChatPanel /></Panel>
    </>
  );
}
