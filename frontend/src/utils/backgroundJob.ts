import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';
import { v4 as uuidv4 } from 'uuid';
import { apiUrl } from '../config';

export const RESULT_UNKNOWN = 'result_unknown';

// Starts a job on the API and resolves with the result it sends to this user's own WebSocket destination.
export const runBackgroundJob = <T>(
  userId: number,
  kind: 'exports' | 'imports',
  start: (uuid: string) => Promise<unknown>
): Promise<T> => {
  const uuid = uuidv4();
  let started = false;
  let client: Client;
  return new Promise<T>((resolve, reject) => {
    // Once started, the job goes on without us: losing the connection doesn't mean it failed.
    const onLost = () =>
      reject(new Error(started ? RESULT_UNKNOWN : 'connection_failed'));
    client = new Client({
      webSocketFactory: () => new SockJS(`${apiUrl}ws`),
      connectHeaders: { token: localStorage.getItem('accessToken') },
      reconnectDelay: 0,
      onStompError: onLost,
      onWebSocketClose: onLost,
      onConnect: () => {
        // Subscribe before starting, or a quick job could finish unheard.
        client.subscribe(
          `/notifications/${userId}/${kind}/${uuid}`,
          ({ body }) => {
            const result = JSON.parse(body);
            if (result.success === false) reject(new Error(result.message));
            else resolve(result);
          }
        );
        started = true;
        // Without a status there was no answer, so the job may have started anyway.
        start(uuid).catch((error) => (error.status ? reject(error) : onLost()));
      }
    });
    client.activate();
  }).finally(() => client.deactivate());
};
