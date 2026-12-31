import { useSyncExternalStore } from 'react';

import {
    CONNECTION_STATUS,
    getConnectionState,
    subscribeToConnection
} from '../services/connectionMonitor';

export function useConnectionStatus() {
    const state = useSyncExternalStore(
        subscribeToConnection,
        getConnectionState,
        getConnectionState
    );

    return {
        ...state,
        isConnected: state.status === CONNECTION_STATUS.CONNECTED
    };
}

export default useConnectionStatus;
