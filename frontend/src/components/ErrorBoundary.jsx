import { Component } from 'react';
import { Alert, Button } from 'react-bootstrap';

/** If a page has a programming error, show a message instead of an empty screen. */
export default class ErrorBoundary extends Component {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    if (!this.state.failed) return this.props.children;
    return (
      <Alert variant="danger" className="m-0">
        <p>This page has a problem. Press F12 and open Console to see the details.</p>
        <Button size="sm" variant="outline-danger" onClick={() => window.location.reload()}>Load the page again</Button>
      </Alert>
    );
  }
}
