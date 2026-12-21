import {
    useCallback,
    useEffect,
    useRef,
    useState
} from 'react';

import {
    getSessionMap,
    movePlayerLocation
} from './explorationApi';

import useRoomPuzzles from '../puzzle/useRoomPuzzles';
import MapRoom from './MapRoom';
import MapPlayerMarker from './MapPlayerMarker';
import RoomDetails from './RoomDetails';
import RoomScene from './RoomScene';
import ExternalDataPuzzle from '../puzzle/ExternalDataPuzzle';
import GameState from '../../components/GameState';
import RoomObjectMarkers from './RoomObjectMarkers';
import useRoomObjectives from './useRoomObjectives';
import MapOverlay from './MapOverlay';

const MAP_WIDTH = 640;
const MAP_HEIGHT = 400;
const MAP_PADDING = 75;

function computeNodePositions(nodes) {
    const positions = new Map();

    if (!nodes || nodes.length === 0) {
        return positions;
    }

    const xs = nodes.map((node) => node.mapX);
    const ys = nodes.map((node) => node.mapY);

    const minX = Math.min(...xs);
    const maxX = Math.max(...xs);
    const minY = Math.min(...ys);
    const maxY = Math.max(...ys);

    const usePercentageScale =
        minX >= 0 &&
        maxX <= 100 &&
        minY >= 0 &&
        maxY <= 100;

    const rangeMinX = usePercentageScale ? 0 : minX;
    const rangeMaxX = usePercentageScale ? 100 : maxX;
    const rangeMinY = usePercentageScale ? 0 : minY;
    const rangeMaxY = usePercentageScale ? 100 : maxY;

    const usableWidth = MAP_WIDTH - MAP_PADDING * 2;
    const usableHeight = MAP_HEIGHT - MAP_PADDING * 2;

    for (const node of nodes) {
        const x = rangeMaxX === rangeMinX
            ? MAP_WIDTH / 2
            : MAP_PADDING +
            ((node.mapX - rangeMinX) /
                (rangeMaxX - rangeMinX)) *
            usableWidth;

        const y = rangeMaxY === rangeMinY
            ? MAP_HEIGHT / 2
            : MAP_PADDING +
            ((node.mapY - rangeMinY) /
                (rangeMaxY - rangeMinY)) *
            usableHeight;

        positions.set(node.id, { x, y });
    }

    return positions;
}

function InvestigationMap({
                              sessionId,
                              inventoryFull,
                              onInventoryChanged,
                              onProgressChanged,
                              onPlayersChanged,
                              syncVersion = 0
                          }) {
    const [mapData, setMapData] = useState(null);
    const [loadedSessionId, setLoadedSessionId] = useState(null);

    const [selectedNodeId, setSelectedNodeId] = useState(null);

    const [loading, setLoading] = useState(true);
    const [moving, setMoving] = useState(false);

    const [error, setError] = useState(null);
    const [errorSessionId, setErrorSessionId] = useState(null);

    const [unavailableMessage, setUnavailableMessage] = useState(null);
    const [unavailableSessionId, setUnavailableSessionId] = useState(null);

    const [mapNotice, setMapNotice] = useState(null);

    const [objectivesVersion, setObjectivesVersion] = useState(0);
    const [pendingFocus, setPendingFocus] = useState(null);
    const [insideRoom, setInsideRoom] = useState(false);
    const [isMapOpen, setIsMapOpen] = useState(false);

    const highlightTimerRef = useRef(null);
    const onPlayersChangedRef = useRef(onPlayersChanged);

    const mapRequestVersionRef = useRef(0);

    const currentMapData =
        sessionId && loadedSessionId === sessionId
            ? mapData
            : null;

    const currentError =
        errorSessionId === sessionId
            ? error
            : null;

    const currentUnavailableMessage =
        unavailableSessionId === sessionId
            ? unavailableMessage
            : null;

    const currentMapLoading =
        Boolean(sessionId) &&
        (
            loading ||
            (
                loadedSessionId !== sessionId &&
                errorSessionId !== sessionId &&
                unavailableSessionId !== sessionId
            )
        );

    const loadMap = useCallback(async () => {
        const requestVersion = ++mapRequestVersionRef.current;

        if (!sessionId) {
            setMapData(null);
            setLoadedSessionId(null);
            setSelectedNodeId(null);

            setError(null);
            setErrorSessionId(null);

            setUnavailableMessage(null);
            setUnavailableSessionId(null);

            setMapNotice(null);

            setLoading(false);
            setMoving(false);

            return;
        }

        setError(null);
        setErrorSessionId(null);

        setUnavailableMessage(null);
        setUnavailableSessionId(null);

        setMapNotice(null);

        setLoading(true);

        try {
            const data = await getSessionMap(sessionId);

            if (requestVersion !== mapRequestVersionRef.current) {
                return;
            }

            if (!data || !Array.isArray(data.nodes)) {
                setMapData(null);
                setLoadedSessionId(sessionId);
                setSelectedNodeId(null);

                setUnavailableMessage(
                    'Mission map data is missing or incomplete.'
                );

                setUnavailableSessionId(sessionId);

                return;
            }

            setMapData(data);
            setLoadedSessionId(sessionId);

            setUnavailableMessage(null);
            setUnavailableSessionId(null);

            setError(null);
            setErrorSessionId(null);

            setSelectedNodeId((previous) => {
                if (data.nodes.some((node) => node.id === previous)) {
                    return previous;
                }

                return data.currentNodeId ??
                    data.nodes[0]?.id ??
                    null;
            });
        } catch (requestError) {
            if (requestVersion !== mapRequestVersionRef.current) {
                return;
            }

            setError(
                requestError.message ||
                'Failed to load the investigation map.'
            );

            setErrorSessionId(sessionId);
        } finally {
            if (requestVersion === mapRequestVersionRef.current) {
                setLoading(false);
            }
        }
    }, [sessionId]);

    useEffect(() => {
        loadMap();

        return () => {
            mapRequestVersionRef.current++;
        };
    }, [loadMap]);

    const handleProgressChanged = useCallback(async () => {
        setObjectivesVersion((previous) => previous + 1);
        await loadMap();
        onProgressChanged?.();
    }, [loadMap, onProgressChanged]);

    const handleInventoryChanged = useCallback(() => {
        setObjectivesVersion((previous) => previous + 1);
        onInventoryChanged?.();
    }, [onInventoryChanged]);

    const puzzleState = useRoomPuzzles({
        sessionId,
        roomId: currentMapData?.currentNodeId ?? null,
        onProgressChanged: handleProgressChanged
    });

    const syncPuzzlesRef = useRef(puzzleState.syncPuzzles);

    useEffect(() => {
        syncPuzzlesRef.current = puzzleState.syncPuzzles;
    }, [puzzleState.syncPuzzles]);

    const currentRoomId = currentMapData?.currentNodeId ?? null;

    const roomObjectives = useRoomObjectives({
        sessionId,
        roomId: currentRoomId,
        puzzles: puzzleState.puzzles,
        puzzlesReady: Boolean(puzzleState.hasCurrentContextData),
        refreshKey: `${syncVersion}-${objectivesVersion}`
    });

    const mapPlayers = currentMapData?.players;

    useEffect(() => {
        onPlayersChangedRef.current = onPlayersChanged;
    }, [onPlayersChanged]);

    useEffect(() => {
        if (Array.isArray(mapPlayers)) {
            onPlayersChangedRef.current?.(mapPlayers);
        }
    }, [mapPlayers]);

    const focusRoomSection = useCallback((section) => {
        const element = document.getElementById(`room-section-${section}`);

        if (!element) {
            return;
        }

        element.scrollIntoView?.({
            behavior: 'smooth',
            block: 'start'
        });

        element.classList.remove('room-section--highlight');
        void element.offsetWidth;
        element.classList.add('room-section--highlight');

        window.clearTimeout(highlightTimerRef.current);

        highlightTimerRef.current = window.setTimeout(() => {
            element.classList.remove('room-section--highlight');
        }, 1600);
    }, []);

    useEffect(() => {
        return () => window.clearTimeout(highlightTimerRef.current);
    }, []);

    useEffect(() => {
        if (!pendingFocus || selectedNodeId !== currentRoomId) {
            return;
        }

        focusRoomSection(pendingFocus);
        setPendingFocus(null);
    }, [
        pendingFocus,
        selectedNodeId,
        currentRoomId,
        focusRoomSection
    ]);

    function handleOpenRoomSection(section) {
        if (!insideRoom && currentRoomId) {
            setSelectedNodeId(currentRoomId);
            setInsideRoom(true);
            setPendingFocus(section);
            return;
        }

        if (section !== 'external' && selectedNodeId !== currentRoomId) {
            setSelectedNodeId(currentRoomId);
            setPendingFocus(section);
            return;
        }

        focusRoomSection(section);
    }

    function handleEnterRoom() {
        if (!currentRoomId) {
            return;
        }

        setSelectedNodeId(currentRoomId);
        setInsideRoom(true);
    }

    const handleCloseMap = useCallback(() => {
        setIsMapOpen(false);
        setMapNotice(null);
    }, []);

    useEffect(() => {
        if (!sessionId || syncVersion === 0) {
            return undefined;
        }

        let cancelled = false;

        const requestVersion = mapRequestVersionRef.current;

        async function syncMapAndPuzzles() {
            try {
                const data = await getSessionMap(sessionId);

                if (
                    cancelled ||
                    requestVersion !== mapRequestVersionRef.current ||
                    !data ||
                    !Array.isArray(data.nodes)
                ) {
                    return;
                }

                setMapData(data);
                setLoadedSessionId(sessionId);

                setError(null);
                setErrorSessionId(null);

                setUnavailableMessage(null);
                setUnavailableSessionId(null);

                setSelectedNodeId((previous) => {
                    if (data.nodes.some((node) => node.id === previous)) {
                        return previous;
                    }

                    return data.currentNodeId ??
                        data.nodes[0]?.id ??
                        null;
                });

                await syncPuzzlesRef.current?.();
            } catch {
                // Keep the existing map state on temporary
                // network failure. Automatic synchronization retries.
            }
        }

        syncMapAndPuzzles();

        return () => {
            cancelled = true;
        };
    }, [sessionId, syncVersion]);

    async function handleMove(targetNodeId) {
        setError(null);
        setErrorSessionId(null);
        setMapNotice(null);

        setMoving(true);

        const requestVersion = mapRequestVersionRef.current;

        try {
            const updated = await movePlayerLocation(
                sessionId,
                targetNodeId
            );

            if (requestVersion !== mapRequestVersionRef.current) {
                return;
            }

            if (!updated || !Array.isArray(updated.nodes)) {
                throw new Error(
                    'The updated mission map data is unavailable.'
                );
            }

            window.clearTimeout(highlightTimerRef.current);
            setPendingFocus(null);
            setObjectivesVersion((previous) => previous + 1);

            setMapData(updated);
            setLoadedSessionId(sessionId);
            setSelectedNodeId(updated.currentNodeId);
            setInsideRoom(Boolean(updated.currentNodeId));
            setIsMapOpen(false);
        } catch (requestError) {
            if (requestVersion === mapRequestVersionRef.current) {
                setError(
                    requestError.message ||
                    'Failed to move to the selected room.'
                );

                setErrorSessionId(sessionId);
            }
        } finally {
            if (requestVersion === mapRequestVersionRef.current) {
                setMoving(false);
            }
        }
    }

    function handleSelectNode(nodeId) {
        setError(null);
        setErrorSessionId(null);
        setMapNotice(null);

        const targetNode = currentMapData?.nodes?.find(
            (node) => node.id === nodeId
        );

        if (!targetNode) {
            return;
        }

        setSelectedNodeId(nodeId);

        if (nodeId === currentRoomId) {
            setInsideRoom(true);
            if (isMapOpen) {
                setIsMapOpen(false);
            }
            return;
        }

        if (isMapOpen) {
            if (targetNode.unlocked === false) {
                setMapNotice(
                    `${targetNode.title} is locked. Complete the required unlock conditions before entering.`
                );
                return;
            }

            const currentRoomNode = currentMapData?.nodes?.find(
                (node) => node.id === currentRoomId
            );
            const currentConnectedIds = new Set(
                currentRoomNode?.connectedNodeIds ?? []
            );

            if (!currentConnectedIds.has(nodeId)) {
                setMapNotice(
                    `${targetNode.title} is not directly connected to your current location.`
                );
                return;
            }

            handleMove(nodeId);
        }
    }

    if (!sessionId) {
        return (
            <section className="game-loading">
                <GameState
                    variant="unavailable"
                    title="Investigation map unavailable"
                    message="An active mission session is required to load the map."
                />
            </section>
        );
    }

    if (!currentMapData && currentMapLoading) {
        return (
            <section className="game-loading">
                <GameState
                    variant="loading"
                    title="Loading investigation map"
                    message="Retrieving mission rooms and connections..."
                />
            </section>
        );
    }

    if (!currentMapData) {
        return (
            <section className="game-loading">
                {currentError ? (
                    <GameState
                        variant="error"
                        title="Unable to load investigation map"
                        message={currentError}
                        actionLabel="Retry"
                        onAction={loadMap}
                    />
                ) : (
                    <GameState
                        variant="unavailable"
                        title="Mission map unavailable"
                        message={
                            currentUnavailableMessage ||
                            'The mission map data is currently unavailable.'
                        }
                    />
                )}
            </section>
        );
    }

    const nodes = currentMapData.nodes ?? [];
    const connections = currentMapData.connections ?? [];

    const positions = computeNodePositions(nodes);

    const nodesById = new Map(
        nodes.map((node) => [node.id, node])
    );

    const currentNode =
        nodesById.get(currentMapData.currentNodeId) ?? null;

    const connectedIds = new Set(
        currentNode?.connectedNodeIds ?? []
    );

    const selectedNode =
        nodesById.get(selectedNodeId) ??
        currentNode ??
        nodes[0] ??
        null;

    const availableMoves = nodes.filter(
        (node) => connectedIds.has(node.id)
    );

    const players = currentMapData.players ?? [];

    const currentPosition = currentNode
        ? positions.get(currentNode.id)
        : null;

    const playersByNode = new Map();

    for (const player of players) {
        if (!player.currentNodeId) {
            continue;
        }

        const list =
            playersByNode.get(player.currentNodeId) ?? [];

        list.push(player);
        playersByNode.set(player.currentNodeId, list);
    }

    // Reusable map panel: same map UI in both normal view and overlay.
    const mapPanel = (
        <div className="investigation-map__map-panel">
            <header className="panel-heading">
                <div>
                    <span className="panel-heading__eyebrow">
                        NAVIGATION
                    </span>

                    <h2>Investigation Map</h2>
                </div>

                <button
                    className="button button--secondary"
                    type="button"
                    onClick={loadMap}
                    disabled={loading || moving}
                >
                    {loading ? 'Refreshing...' : 'Refresh'}
                </button>
            </header>

            {loading && (
                <GameState
                    variant="loading"
                    message="Refreshing investigation map..."
                    compact
                />
            )}

            {moving && (
                <GameState
                    variant="loading"
                    message="Moving to selected room..."
                    compact
                />
            )}

            {nodes.length === 0 ? (
                <GameState
                    variant="empty"
                    title="No rooms available"
                    message="No investigation rooms were found for this mission version."
                />
            ) : (
                <div className="investigation-map__canvas">
                    <svg
                        className="investigation-map__connections"
                        viewBox={`0 0 ${MAP_WIDTH} ${MAP_HEIGHT}`}
                        preserveAspectRatio="none"
                    >
                        {connections.map((connection) => {
                            const from = positions.get(
                                connection.sourceNodeId
                            );

                            const to = positions.get(
                                connection.targetNodeId
                            );

                            if (!from || !to) {
                                return null;
                            }

                            const neighborNode =
                                connection.sourceNodeId ===
                                currentMapData.currentNodeId
                                    ? nodesById.get(
                                        connection.targetNodeId
                                    )
                                    : connection.targetNodeId ===
                                    currentMapData.currentNodeId
                                        ? nodesById.get(
                                            connection.sourceNodeId
                                        )
                                        : null;

                            const isReachableEdge = Boolean(
                                neighborNode &&
                                neighborNode.unlocked !== false
                            );

                            return (
                                <line
                                    key={`${connection.sourceNodeId}-${connection.targetNodeId}`}
                                    x1={from.x}
                                    y1={from.y}
                                    x2={to.x}
                                    y2={to.y}
                                    className={
                                        isReachableEdge
                                            ? 'map-connection map-connection--reachable'
                                            : 'map-connection'
                                    }
                                />
                            );
                        })}
                    </svg>

                    {nodes.map((node) => (
                        <MapRoom
                            key={node.id}
                            node={node}
                            position={positions.get(node.id)}
                            isCurrent={
                                node.id === currentMapData.currentNodeId
                            }
                            isConnected={connectedIds.has(node.id)}
                            isSelected={
                                selectedNode?.id === node.id
                            }
                            disabled={moving}
                            onSelect={handleSelectNode}
                            objectiveSummary={
                                node.id === currentMapData.currentNodeId &&
                                roomObjectives.ready
                                    ? roomObjectives.summary
                                    : null
                            }
                        />
                    ))}

                    {currentNode && currentPosition && roomObjectives.ready && (
                        <RoomObjectMarkers
                            roomTitle={currentNode.title}
                            openBySection={roomObjectives.openBySection}
                            complete={roomObjectives.summary.complete}
                            left={`${(currentPosition.x / MAP_WIDTH) * 100}%`}
                            top={`${((currentPosition.y - 30) / MAP_HEIGHT) * 100}%`}
                            onOpen={handleOpenRoomSection}
                        />
                    )}

                    {nodes.map((node) => {
                        const playersHere =
                            playersByNode.get(node.id);

                        const position = positions.get(node.id);

                        if (!playersHere || !position) {
                            return null;
                        }

                        return (
                            <div
                                key={`players-${node.id}`}
                                className="investigation-map__player-markers"
                                style={{
                                    left: `${(position.x / MAP_WIDTH) * 100}%`,
                                    top: `${((position.y + 42) / MAP_HEIGHT) * 100}%`
                                }}
                            >
                                {playersHere.map((player) => (
                                    <MapPlayerMarker
                                        key={player.userId}
                                        player={player}
                                    />
                                ))}
                            </div>
                        );
                    })}
                </div>
            )}

            {players.length > 0 && (
                <div className="investigation-map__players">
                    <span className="investigation-map__players-label">
                        Players
                    </span>

                    {players.map((player) => (
                        <span
                            key={player.userId}
                            className="player-location"
                        >
                            {player.currentPlayer
                                ? 'You'
                                : player.displayName}

                            <span>
                                {nodesById.get(player.currentNodeId)?.title
                                    ?? 'Unknown room'}
                            </span>
                        </span>
                    ))}
                </div>
            )}

            {mapNotice && (
                <div className="room-details__hint" role="status">
                    {mapNotice}
                </div>
            )}

            {currentError && (
                <GameState
                    variant="error"
                    message={currentError}
                    actionLabel="Retry"
                    onAction={loadMap}
                    compact
                />
            )}
        </div>
    );

    if (insideRoom && currentNode) {
        return (
            <div className="room-scene-container">
                <RoomScene room={currentNode}>
                    <RoomDetails
                        key={`scene-${currentNode.id}`}
                        sessionId={sessionId}
                        room={currentNode}
                        puzzleState={puzzleState}
                        syncVersion={syncVersion}
                        isCurrent
                        isConnected={false}
                        availableMoves={[]}
                        moving={moving}
                        onMove={handleMove}
                        onProgressChanged={handleProgressChanged}
                        playersHere={playersByNode.get(currentNode.id) ?? []}
                        inventoryFull={inventoryFull}
                        onInventoryChanged={handleInventoryChanged}
                        roomObjectives={roomObjectives}
                        onFocusSection={handleOpenRoomSection}
                        hideHeader
                    />

                    <ExternalDataPuzzle
                        key={`external-${currentNode.id}`}
                        sessionId={sessionId}
                        puzzleState={puzzleState}
                    />

                    {currentError && (
                        <GameState
                            variant="error"
                            message={currentError}
                            actionLabel="Retry"
                            onAction={loadMap}
                            compact
                        />
                    )}
                </RoomScene>

                <button
                    type="button"
                    className="button button--primary room-scene-map-button"
                    onClick={() => {
                        setMapNotice(null);
                        setIsMapOpen(true);
                    }}
                    aria-haspopup="dialog"
                    aria-expanded={isMapOpen}
                    aria-controls="investigation-map-overlay"
                >
                    Open Investigation Map
                </button>

                <MapOverlay
                    open={isMapOpen}
                    onClose={handleCloseMap}
                >
                    {mapPanel}
                </MapOverlay>
            </div>
        );
    }

    return (
        <section className="investigation-map">
            <ExternalDataPuzzle
                sessionId={sessionId}
                puzzleState={puzzleState}
            />

            {mapPanel}

            <div className="investigation-map__room-panel">
                {nodes.length === 0 ? (
                    <GameState
                        variant="unavailable"
                        title="Room details unavailable"
                        message="There are no rooms available to display."
                    />
                ) : (
                    <RoomDetails
                        key={selectedNode?.id ?? 'no-room'}
                        sessionId={sessionId}
                        room={selectedNode}
                        puzzleState={puzzleState}
                        syncVersion={syncVersion}
                        isCurrent={
                            selectedNode?.id ===
                            currentMapData.currentNodeId
                        }
                        isConnected={
                            selectedNode
                                ? connectedIds.has(selectedNode.id)
                                : false
                        }
                        availableMoves={availableMoves}
                        moving={moving}
                        onMove={handleMove}
                        onProgressChanged={handleProgressChanged}
                        playersHere={
                            selectedNode
                                ? playersByNode.get(selectedNode.id) ?? []
                                : []
                        }
                        inventoryFull={inventoryFull}
                        onInventoryChanged={handleInventoryChanged}
                        roomObjectives={roomObjectives}
                        onFocusSection={handleOpenRoomSection}
                        onEnterRoom={handleEnterRoom}
                    />
                )}
            </div>
        </section>
    );
}

export default InvestigationMap;
