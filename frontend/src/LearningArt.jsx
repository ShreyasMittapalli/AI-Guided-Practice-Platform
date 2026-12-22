import React from 'react'

export default function LearningArt() {
  return <svg className="learning-art" viewBox="0 0 450 300" role="img" aria-label="A glowing ringed planet surrounded by stars">
    <defs>
      <radialGradient id="planetGlow">
        <stop stopColor="#9671ff" stopOpacity=".5"/><stop offset="1" stopColor="#8864ff" stopOpacity="0"/>
      </radialGradient>
      <radialGradient id="planetBody" cx="28%" cy="23%" r="78%">
        <stop stopColor="#e0ceff"/><stop offset=".24" stopColor="#a887ff"/><stop offset=".58" stopColor="#684bc4"/>
        <stop offset=".84" stopColor="#34297d"/><stop offset="1" stopColor="#171a4a"/>
      </radialGradient>
      <linearGradient id="ringColor" x1="0" y1="0" x2="1" y2="1">
        <stop stopColor="#7f71e8" stopOpacity=".25"/><stop offset=".3" stopColor="#a9a6ff"/>
        <stop offset=".58" stopColor="#f2b8e6"/><stop offset=".82" stopColor="#998aff"/><stop offset="1" stopColor="#6258bd" stopOpacity=".25"/>
      </linearGradient>
      <clipPath id="planetClip"><circle cx="231" cy="144" r="77"/></clipPath>
    </defs>
    <circle cx="231" cy="144" r="137" fill="url(#planetGlow)"/>
    <g fill="none" stroke="#a498ff" opacity=".43" strokeWidth="1.2">
      <ellipse cx="228" cy="150" rx="173" ry="96" transform="rotate(-19 228 150)" strokeDasharray="3 7"/>
      <path d="M48 202c20 37 68 59 123 65M318 39c34 9 61 28 77 54" strokeLinecap="round"/>
    </g>
    <g transform="rotate(-17 231 144)" fill="none" stroke="url(#ringColor)">
      <ellipse cx="231" cy="144" rx="142" ry="32" strokeWidth="10" opacity=".72"/>
      <ellipse cx="231" cy="144" rx="154" ry="39" strokeWidth="2" opacity=".65"/>
    </g>
    <circle cx="231" cy="144" r="77" fill="url(#planetBody)"/>
    <g clipPath="url(#planetClip)" fill="none" transform="rotate(-17 231 144)">
      <path d="M139 103c47 21 101-12 176 3M141 121c57 25 112-12 174 1M143 153c58 19 111-13 177-2M147 175c53 20 118-9 174-1"
        stroke="#e5c2ff" strokeWidth="8" opacity=".19"/>
      <path d="M148 112c49 21 104-14 169 2M146 139c54 22 115-14 175-2M156 188c49 14 106-9 153-3"
        stroke="#392679" strokeWidth="4" opacity=".28"/>
    </g>
    <circle cx="231" cy="144" r="76.5" fill="none" stroke="#c9b4ff" strokeOpacity=".44"/>
    <g transform="rotate(-17 231 144)" fill="none" stroke="url(#ringColor)" strokeLinecap="round">
      <path d="M89 144c0 18 64 32 142 32s142-14 142-32" strokeWidth="10" opacity=".9"/>
      <path d="M77 144c0 22 69 39 154 39s154-17 154-39" strokeWidth="2" opacity=".8"/>
    </g>
    <g fill="#e1d5ff">
      <path d="m80 71 3.5 10 10 3.5-10 3.5-3.5 10-3.5-10-10-3.5 10-3.5Z"/>
      <path d="m358 58 2.5 7 7 2.5-7 2.5-2.5 7-2.5-7-7-2.5 7-2.5Z"/>
      <path d="m326 221 3 8 8 3-8 3-3 8-3-8-8-3 8-3Z"/>
      <circle cx="128" cy="43" r="2.5"/><circle cx="391" cy="120" r="3"/><circle cx="105" cy="239" r="2.5"/>
      <circle cx="291" cy="32" r="2"/><circle cx="56" cy="151" r="2"/>
    </g>
    <g fill="#f5b9dc"><circle cx="112" cy="104" r="2.5"/><circle cx="370" cy="195" r="2.5"/></g>
    <g fill="none" stroke="#a999ff" strokeWidth="1.4" opacity=".75">
      <path d="m49 116 17-10 13 8 13-10"/><path d="m345 263 15-12 18 5 12-15"/>
    </g>
    <g fill="#c8bcff"><circle cx="49" cy="116" r="2.5"/><circle cx="66" cy="106" r="2.5"/><circle cx="79" cy="114" r="2.5"/><circle cx="92" cy="104" r="2.5"/>
      <circle cx="345" cy="263" r="2.5"/><circle cx="360" cy="251" r="2.5"/><circle cx="378" cy="256" r="2.5"/><circle cx="390" cy="241" r="2.5"/></g>
  </svg>
}