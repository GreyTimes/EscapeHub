import { useEffect, useRef, useState } from 'react';

import {
    getSessionMap,
    movePlayerLocation
} from './explorationApi';

import useRoomPuzzles from '../puzzle/useRoomPuzzles';
import MapRoom from './MapRoom';
import MapPlayerMarker from './MapPlayerMarker';
import RoomDetails from './RoomDetails';
import ExternalDataPuzzle from '../puzzle/ExternalDataPuzzle';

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
                              syncVersion = 0
                          }) {
    const [mapData, setMapData] = useState(null);
    const [selectedNodeId, setSelectedNodeId] = useState(null);

    const [loading, setLoading] = useState(true);
    const [moving, setMoving] = useState(false);
    const [error, setError] = useState(null);

    const puzzleState = useRoomPuzzles({
        sessionId,
        roomId: mapData?.currentNodeId ?? null,
        onProgressChanged: handleProgressChanged
    });

    async function loadMap() {
        setError(null);
        setLoading(true);

        try {
            const data = await getSessionMap(sessionId);

            setMapData(data);

            setSelectedNodeId((previous) => {
                if (data.nodes?.some((node) => node.id === previous)) {
                    return previous;
                }

                return data.currentNodeId ?? data.nodes?.[0]?.id ?? null;
            });
        } catch (requestError) {
            setError(requestError.message);
        } finally {
            setLoading(false);
        }
    }

    useEffect(() => {
        if (sessionId) {
            loadMap();
        }
    }, [sessionId]);

    const syncPuzzlesRef = useRef(puzzleState.syncPuzzles);

    useEffect(() => {
        syncPuzzlesRef.current = puzzleState.syncPuzzles;
    }, [puzzleState.syncPuzzles]);

    useEffect(() => {
        if (!sessionId || syncVersion === 0) {
            return undefined;
        }

        let cancelled = false;

        async function syncMapAndPuzzles() {
            try {
                const data = await getSessionMap(sessionId);

                if (cancelled || !data) {
                    return;
                }

                setMapData(data);
                setSelectedNodeId((previous) => {
                    if (data.nodes?.some((node) => node.id === previous)) {
                        return previous;
                    }

                    return data.currentNodeId ?? data.nodes?.[0]?.id ?? null;
                });

                await syncPuzzlesRef.current?.();
            } catch {
                // Keep existing map state on temporary network failure
            }
        }

        syncMapAndPuzzles();

        return () => {
            cancelled = true;
        };
    }, [sessionId, syncVersion]);

    function handleSelectNode(nodeId) {
        setError(null);
        setSelectedNodeId(nodeId);
    }

    async function handleMove(targetNodeId) {
        setError(null);
        setMoving(true);

        try {
            const updated = await movePlayerLocation(
                sessionId,
                targetNodeId
            );

            setMapData(updated);
            setSelectedNodeId(updated.currentNodeId);
        } catch (requestError) {
            setError(requestError.message);
        } finally {
            setMoving(false);
        }
    }

    async function handleProgressChanged() {
        await loadMap();
        onProgressChanged?.();
    }

    if (loading && !mapData) {
        return (
            <section className="game-loading">
                Loading investigation map...
            </section>
        );
    }

    if (!mapData) {
        return (
            <section className="game-loading">
                {error && <p role="alert">{error}</p>}

                <button
                    className="button button--primary"
                    type="button"
                    onClick={loadMap}
                >
                    Retry
                </button>
            </section>
        );
    }

    const nodes = mapData.nodes ?? [];
    const connections = mapData.connections ?? [];

    const positions = computeNodePositions(nodes);

    const nodesById = new Map(
        nodes.map((node) => [node.id, node])
    );

    const currentNode =
        nodesById.get(mapData.currentNodeId) ?? null;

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

    const players = mapData.players ?? [];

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

    return (
        <section className="investigation-map">
            {/* Left: External Data Puzzles */}
            <ExternalDataPuzzle
                sessionId={sessionId}
                puzzleState={puzzleState}
            />

            {/* Center: Investigation Map */}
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

                {nodes.length === 0 ? (
                    <div className="game-empty-state">
                        No rooms found for this mission version.
                    </div>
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
                                    mapData.currentNodeId
                                        ? nodesById.get(
                                            connection.targetNodeId
                                        )
                                        : connection.targetNodeId ===
                                        mapData.currentNodeId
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
                                    node.id === mapData.currentNodeId
                                }
                                isConnected={connectedIds.has(node.id)}
                                isSelected={
                                    selectedNode?.id === node.id
                                }
                                disabled={moving}
                                onSelect={handleSelectNode}
                            />
                        ))}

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

                {error && (
                    <p className="game-error" role="alert">
                        {error}
                    </p>
                )}
            </div>

            {/* Right: Selected room */}

            <div className="investigation-map__room-panel">
                <RoomDetails
                    sessionId={sessionId}
                    room={selectedNode}
                    puzzleState={puzzleState}
                    isCurrent={
                        selectedNode?.id === mapData.currentNodeId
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
                    onInventoryChanged={onInventoryChanged}
                />
            </div>
        </section>
    );
}

export default InvestigationMap;