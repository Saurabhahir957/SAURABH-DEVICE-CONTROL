import React from 'react';
export const Err = ({ e }) => e ? <p className="err" role="alert">{e}</p> : null;
export const Badge = ({ on, children }) => <span className={'badge ' + (on === true ? 'ok' : on === false ? 'off' : '')}>{children}</span>;
export const Card = ({ title, children, right }) => <section className="card"><div className="row"><h3>{title}</h3>{right}</div>{children}</section>;
export const Table = ({ cols, rows, empty = 'Nothing here yet.' }) => rows?.length ? <div className="scroll"><table><thead><tr>{cols.map(c => <th key={c[0]}>{c[0]}</th>)}</tr></thead><tbody>{rows.map((r, i) => <tr key={r.id || i}>{cols.map(c => <td key={c[0]} data-l={c[0]}>{c[1](r)}</td>)}</tr>)}</tbody></table></div> : <p className="muted">{empty}</p>;
