
import { ROOM_ENVIRONMENT_IDS } from './roomEnvironmentCatalog';

function ArchiveBackdrop({ plaqueText }) {
    return (
        <>
            <rect x="-2000" y="-1000" width="5280" height="1560" fill="#2b3a4e" />
            <rect x="-2000" y="470" width="5280" height="90" fill="#26344a" />
            <rect x="-2000" y="560" width="5280" height="200" fill="#1c2635" />
            <path d="M-2000 610H3280M-2000 670H3280M-2000 730H3280" stroke="#223044" strokeWidth="2" />

            <rect
                x="370"
                y="66"
                width="260"
                height="92"
                rx="6"
                fill="#33445a"
                stroke="#71849c"
                strokeWidth="3"
                data-anchor-id="archive.accession-plaque"
            />

            {plaqueText ? (
                <>
                    <text x="500" y="104" textAnchor="middle" fontSize="14" letterSpacing="3" fill="#b8c6d6">
                        ACCESSION
                    </text>
                    <text x="500" y="140" textAnchor="middle" fontSize="34" fontWeight="700" fill="#f2f5f9">
                        {plaqueText}
                    </text>
                </>
            ) : (
                <>
                    <rect x="420" y="100" width="160" height="10" rx="3" fill="#5a6d86" />
                    <rect x="440" y="120" width="120" height="16" rx="3" fill="#71849c" />
                </>
            )}

            <g fill="#33445b" stroke="#41536a" strokeWidth="2">
                <rect
                    x="190"
                    y="250"
                    width="120"
                    height="310"
                    data-anchor-id="archive.left-cabinet"
                />
                <rect
                    x="700"
                    y="250"
                    width="150"
                    height="310"
                    data-anchor-id="archive.right-shelving"
                />
            </g>

            <g fill="#41536a">
                <rect x="204" y="270" width="92" height="56" />
                <rect x="204" y="340" width="92" height="56" />
                <rect x="204" y="410" width="92" height="56" />
                <rect x="204" y="480" width="92" height="56" />
                <rect x="714" y="270" width="54" height="40" />
                <rect x="782" y="270" width="54" height="40" />
                <rect x="714" y="330" width="122" height="40" />
                <rect x="714" y="390" width="54" height="40" />
                <rect x="782" y="390" width="54" height="40" />
                <rect x="714" y="450" width="122" height="40" />
            </g>

            <g fill="#5a6d86">
                <rect x="240" y="294" width="20" height="6" />
                <rect x="240" y="364" width="20" height="6" />
                <rect x="240" y="434" width="20" height="6" />
                <rect x="240" y="504" width="20" height="6" />
            </g>

            <rect
                x="370"
                y="430"
                width="260"
                height="130"
                fill="#3a4a5f"
                stroke="#4a5d75"
                strokeWidth="2"
                data-anchor-id="archive.central-counter"
            />
            <rect x="355" y="418" width="290" height="16" fill="#46586f" />
            <rect x="455" y="398" width="90" height="20" rx="2" fill="#6b5a45" />
            <rect x="499" y="398" width="2" height="20" fill="#3b3227" />
        </>
    );
}

function LibraryBackdrop() {
    return (
        <>
            <rect x="-2000" y="-1000" width="5280" height="1560" fill="#30352f" />
            <rect x="-2000" y="560" width="5280" height="200" fill="#22261f" />
            <path d="M-2000 620H3280M-2000 690H3280" stroke="#2a2e27" strokeWidth="2" />

            <path
                d="M430 300V150a70 70 0 0 1 140 0V300Z"
                fill="#3e4a52"
                stroke="#55605a"
                strokeWidth="4"
                data-anchor-id="library.arch-window"
            />
            <path d="M500 80V300M430 200H570" stroke="#55605a" strokeWidth="4" />

            <g fill="#3a3f37" stroke="#4b5148" strokeWidth="2">
                <rect
                    x="180"
                    y="120"
                    width="170"
                    height="440"
                    data-anchor-id="library.left-bookshelf"
                />
                <rect
                    x="660"
                    y="120"
                    width="190"
                    height="440"
                    data-anchor-id="library.right-bookshelf"
                />
            </g>

            <path
                d="M180 220H350M180 320H350M180 420H350M180 520H350M660 220H850M660 320H850M660 420H850M660 520H850"
                stroke="#4b5148"
                strokeWidth="6"
            />

            <g fill="#6a5b47">
                <rect x="192" y="170" width="16" height="47" />
                <rect x="232" y="176" width="14" height="41" />
                <rect x="290" y="168" width="18" height="49" />
                <rect x="200" y="272" width="16" height="45" />
                <rect x="262" y="270" width="14" height="47" />
                <rect x="214" y="472" width="18" height="45" />
                <rect x="300" y="470" width="16" height="47" />
                <rect x="676" y="172" width="16" height="45" />
                <rect x="740" y="270" width="18" height="47" />
                <rect x="800" y="372" width="14" height="45" />
                <rect x="690" y="470" width="16" height="47" />
            </g>

            <g fill="#4f5d55">
                <rect x="210" y="172" width="18" height="45" />
                <rect x="250" y="270" width="14" height="47" />
                <rect x="232" y="372" width="18" height="45" />
                <rect x="694" y="170" width="18" height="47" />
                <rect x="760" y="172" width="16" height="45" />
                <rect x="706" y="372" width="18" height="45" />
                <rect x="760" y="470" width="18" height="47" />
            </g>

            <g fill="#5c5048">
                <rect x="248" y="176" width="16" height="41" />
                <rect x="218" y="372" width="14" height="45" />
                <rect x="278" y="372" width="16" height="45" />
                <rect x="714" y="272" width="16" height="45" />
                <rect x="820" y="170" width="16" height="47" />
                <rect x="726" y="470" width="14" height="47" />
            </g>

            <rect
                x="400"
                y="450"
                width="200"
                height="16"
                fill="#5b4c3c"
                data-anchor-id="library.reading-table"
            />
            <rect x="414" y="466" width="12" height="94" fill="#4a3e31" />
            <rect x="574" y="466" width="12" height="94" fill="#4a3e31" />
            <rect x="430" y="476" width="140" height="34" fill="#4f4235" stroke="#3b3127" strokeWidth="2" />
            <circle cx="500" cy="493" r="5" fill="#a88e5c" />

            <path
                d="M545 450V408M528 408H562L554 390H536Z"
                stroke="#a88e5c"
                strokeWidth="3"
                fill="#a88e5c"
                data-anchor-id="library.table-lamp"
            />
            <rect x="455" y="438" width="50" height="12" fill="#c9bb9a" />
        </>
    );
}

function OfficeBackdrop() {
    return (
        <>
            <rect x="-2000" y="-1000" width="5280" height="1560" fill="#33303d" />
            <rect x="-2000" y="540" width="5280" height="20" fill="#2c2935" />
            <rect x="-2000" y="560" width="5280" height="200" fill="#23212b" />
            <ellipse cx="510" cy="660" rx="300" ry="62" fill="#2d2a37" stroke="#3a3646" strokeWidth="3" />

            <rect
                x="420"
                y="110"
                width="170"
                height="130"
                fill="#463f50"
                stroke="#6b5f6e"
                strokeWidth="6"
                data-anchor-id="office.wall-painting"
            />
            <path d="M438 220L480 168L512 200L540 176L572 220Z" fill="#5d5466" />
            <circle cx="548" cy="146" r="12" fill="#6b5f6e" />

            <rect
                x="700"
                y="230"
                width="140"
                height="330"
                fill="#3d3847"
                stroke="#4d4758"
                strokeWidth="2"
                data-anchor-id="office.right-cabinet"
            />
            <path d="M700 340H840M700 450H840" stroke="#4d4758" strokeWidth="2" />
            <g fill="#6b5f6e">
                <rect x="755" y="282" width="30" height="6" />
                <rect x="755" y="392" width="30" height="6" />
                <rect x="755" y="502" width="30" height="6" />
            </g>

            <rect
                x="210"
                y="290"
                width="70"
                height="140"
                rx="10"
                fill="#3a3546"
                data-anchor-id="office.left-chair"
            />
            <rect x="200" y="420" width="90" height="20" rx="4" fill="#443e51" />
            <rect x="210" y="440" width="10" height="120" fill="#3a3546" />
            <rect x="270" y="440" width="10" height="120" fill="#3a3546" />

            <rect
                x="320"
                y="420"
                width="320"
                height="18"
                fill="#5b4c3c"
                data-anchor-id="office.central-desk"
            />
            <rect x="335" y="438" width="290" height="122" fill="#4f4235" stroke="#3b3127" strokeWidth="2" />
            <path d="M480 438V560" stroke="#3b3127" strokeWidth="2" />
            <rect x="510" y="470" width="80" height="10" fill="#3b3127" />

            <rect
                x="400"
                y="402"
                width="80"
                height="18"
                fill="#d8cfbd"
                transform="rotate(-4 440 411)"
                data-anchor-id="office.desk-document"
            />
            <path
                d="M590 420V372M570 372H610L600 350H580Z"
                stroke="#a88e5c"
                strokeWidth="3"
                fill="#a88e5c"
                data-anchor-id="office.desk-lamp"
            />
        </>
    );
}

function VaultBackdrop() {
    return (
        <>
            <rect x="-2000" y="-1000" width="5280" height="1560" fill="#252e36" />
            <rect x="-2000" y="560" width="5280" height="200" fill="#1a2027" />
            <path
                d="M-2000 600H3280M-2000 650H3280M-2000 710H3280M200 560L150 760M500 560L500 760M800 560L850 760"
                stroke="#202830"
                strokeWidth="2"
            />
            <path d="M170 40H880M170 64H880" stroke="#36414b" strokeWidth="10" />

            <circle
                cx="500"
                cy="320"
                r="170"
                fill="#2e3842"
                stroke="#46525e"
                strokeWidth="10"
                data-anchor-id="vault.door-wheel"
            />
            <circle cx="500" cy="320" r="130" fill="#36414b" stroke="#4f5b67" strokeWidth="4" />

            <g fill="#5c6875">
                <circle cx="500" cy="168" r="9" />
                <circle cx="500" cy="472" r="9" />
                <circle cx="348" cy="320" r="9" />
                <circle cx="652" cy="320" r="9" />
                <circle cx="392" cy="212" r="9" />
                <circle cx="608" cy="212" r="9" />
                <circle cx="392" cy="428" r="9" />
                <circle cx="608" cy="428" r="9" />
            </g>

            <circle cx="500" cy="320" r="44" fill="#2a333c" stroke="#7a8794" strokeWidth="5" />
            <path
                d="M500 250V390M430 320H570M451 271L549 369M549 271L451 369"
                stroke="#7a8794"
                strokeWidth="7"
                strokeLinecap="round"
            />
            <circle cx="500" cy="320" r="14" fill="#8e9aa6" />

            <g
                fill="#2e3842"
                stroke="#46525e"
                strokeWidth="2"
                data-anchor-id="vault.security-panel"
            >
                <rect x="720" y="160" width="60" height="60" />
                <rect x="790" y="160" width="60" height="60" />
                <rect x="720" y="230" width="60" height="60" />
                <rect x="790" y="230" width="60" height="60" />
                <rect x="720" y="300" width="60" height="60" />
                <rect x="790" y="300" width="60" height="60" />
                <rect x="720" y="370" width="60" height="60" />
                <rect x="790" y="370" width="60" height="60" />
            </g>

            <rect x="190" y="150" width="14" height="410" fill="#36414b" />
            <rect x="182" y="300" width="30" height="20" fill="#46525e" />
        </>
    );
}

function NeutralBackdrop() {
    return (
        <>
            <rect x="-2000" y="-1000" width="5280" height="1560" fill="#2b3644" />
            <rect x="-2000" y="480" width="5280" height="80" fill="#27313e" />
            <rect x="-2000" y="560" width="5280" height="200" fill="#1d2531" />
            <path d="M-2000 620H3280M-2000 690H3280" stroke="#222b38" strokeWidth="2" />

            <rect
                x="420"
                y="110"
                width="200"
                height="160"
                fill="#34445a"
                stroke="#4a5b70"
                strokeWidth="6"
                data-anchor-id="neutral.wall-frame"
            />
            <path d="M520 110V270M420 190H620" stroke="#4a5b70" strokeWidth="4" />

            <rect
                x="380"
                y="440"
                width="280"
                height="16"
                fill="#46586f"
                data-anchor-id="neutral.side-table"
            />
            <rect x="396" y="456" width="12" height="104" fill="#3a4a5f" />
            <rect x="632" y="456" width="12" height="104" fill="#3a4a5f" />
        </>
    );
}

const BACKDROPS = {
    [ROOM_ENVIRONMENT_IDS.ARCHIVE]: ArchiveBackdrop,
    [ROOM_ENVIRONMENT_IDS.LIBRARY]: LibraryBackdrop,
    [ROOM_ENVIRONMENT_IDS.OFFICE]: OfficeBackdrop,
    [ROOM_ENVIRONMENT_IDS.VAULT]: VaultBackdrop,
    [ROOM_ENVIRONMENT_IDS.NEUTRAL]: NeutralBackdrop
};

function RoomBackdrop({
                          theme = ROOM_ENVIRONMENT_IDS.NEUTRAL,
                          plaqueText = null
                      }) {
    const environmentId = Object.prototype.hasOwnProperty.call(
        BACKDROPS,
        theme
    )
        ? theme
        : ROOM_ENVIRONMENT_IDS.NEUTRAL;

    const Backdrop = BACKDROPS[environmentId];

    return (
        <svg
            className="room-scene__backdrop"
            viewBox="0 0 1280 760"
            preserveAspectRatio="xMidYMax meet"
            aria-hidden="true"
            focusable="false"
            data-theme={theme}
            data-environment-id={environmentId}
            fontFamily="Inter, system-ui, sans-serif"
        >
            <g transform="translate(120 0)">
                <Backdrop plaqueText={plaqueText} />
            </g>
        </svg>
    );
}

export default RoomBackdrop;
