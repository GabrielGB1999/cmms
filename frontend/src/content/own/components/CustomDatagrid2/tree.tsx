import { Box, IconButton } from '@mui/material';
import ChevronRightIcon from '@mui/icons-material/ChevronRight';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import { useTranslation } from 'react-i18next';

// A row of a lazily loaded tree: `hierarchy` is the ids from its root to itself
export interface TreeRow {
  id: number;
  hierarchy: number[];
  hasChildren?: boolean;
}

// The rows to show, in order: each row followed by its children while it is
// expanded. Siblings keep the order they have in `rows` (the server's sort).
export const flattenTree = <T extends TreeRow>(
  rows: T[],
  expanded: Record<number, boolean>
): (T & { depth: number })[] => {
  const children = new Map<number, T[]>();
  rows.forEach((row) => {
    const parent = row.hierarchy[row.hierarchy.length - 2] ?? 0;
    children.set(parent, [...(children.get(parent) ?? []), row]);
  });
  const result: (T & { depth: number })[] = [];
  const visit = (parent: number) =>
    children.get(parent)?.forEach((row) => {
      result.push({ ...row, depth: row.hierarchy.length - 1 });
      if (expanded[row.id]) visit(row.id);
    });
  visit(0);
  return result;
};

// Expand/collapse chevron, indented by depth. Space on its cell presses it.
export function TreeToggle({
  row,
  expanded,
  onToggle
}: {
  row: TreeRow & { depth?: number; name?: string };
  expanded: boolean;
  onToggle: () => void;
}) {
  const { t }: { t: any } = useTranslation();
  return (
    <Box sx={{ pl: (row.depth ?? 0) * 2, display: 'flex' }}>
      {row.hasChildren ? (
        <IconButton
          size="small"
          sx={{ color: 'inherit', p: 0.5 }}
          aria-expanded={expanded}
          aria-label={t(expanded ? 'hide_children' : 'see_children')}
          onClick={(event) => {
            event.stopPropagation();
            onToggle();
          }}
        >
          {expanded ? (
            <ExpandMoreIcon fontSize="small" />
          ) : (
            <ChevronRightIcon fontSize="small" />
          )}
        </IconButton>
      ) : (
        <Box sx={{ width: 28 }} />
      )}
    </Box>
  );
}
