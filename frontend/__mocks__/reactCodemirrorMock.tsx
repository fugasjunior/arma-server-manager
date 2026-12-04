type Props = {value?: string; onChange?: (value: string) => void};

export default function CodeMirrorMock({value, onChange}: Props) {
    return <textarea value={value ?? ''} onChange={(e) => onChange?.(e.target.value)} readOnly={!onChange} />;
}
