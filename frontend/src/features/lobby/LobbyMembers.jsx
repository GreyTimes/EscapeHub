function LobbyMembers({
    members,
    createdByUserId,
    currentUserId,
    memberNames = {}
}) {
    if (!members || members.length === 0) {
        return <p>No participants in this lobby yet.</p>;
    }

    function nameOf(member) {
        if (member.userId === currentUserId) {
            return 'You';
        }

        return member.displayName || memberNames[member.userId] || 'Team member';
    }

    return (
        <div className="lobby-members">
            <h3>Members ({members.length}/6)</h3>
            <ul className="lobby-members__list">
                {members.map((member) => {
                    const displayName = nameOf(member);

                    return (
                        <li key={member.id} className="lobby-members__item">
                            <span className="lobby-members__avatar" aria-hidden="true">
                                {displayName.charAt(0).toUpperCase()}
                            </span>
                            <span>{displayName}</span>
                            {member.userId === createdByUserId && (
                                <span className="lobby-members__badge">Leader</span>
                            )}
                        </li>
                    );
                })}
            </ul>
        </div>
    );
}

export default LobbyMembers;