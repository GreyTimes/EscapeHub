function LobbyMembers({
    members,
    createdByUserId,
    currentUserId,
    memberNames = {}
}) {
    if (!members || members.length === 0) {
        return <p>No participants in this lobby yet.</p>;
    }

    function nameOf(userId) {
        if (userId === currentUserId) {
            return 'You';
        }

        return memberNames[userId] || 'Team member';
    }

    return (
        <div className="lobby-members">
            <h3>Members ({members.length}/6)</h3>
            <ul className="lobby-members__list">
                {members.map((member) => (
                    <li key={member.id} className="lobby-members__item">
                        <span className="lobby-members__avatar" aria-hidden="true">
                            {nameOf(member.userId).charAt(0).toUpperCase()}
                        </span>
                        <span>{nameOf(member.userId)}</span>
                        {member.userId === createdByUserId && (
                            <span className="lobby-members__badge">Leader</span>
                        )}
                    </li>
                ))}
            </ul>
        </div>
    );
}

export default LobbyMembers;
