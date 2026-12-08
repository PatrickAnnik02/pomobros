import { BrowserRouter, Route, Routes } from 'react-router';
import { LobbyPage } from '../features/lobby/LobbyPage.tsx';
import { RoomPage } from '../features/room/RoomPage.tsx';
import { NotFound } from '../shared/ui/NotFound.tsx';

const LOBBY_PATH = '/';
const ROOM_PATH = '/r/:code';
const ANY_PATH = '*';

/** The routes: the lobby, and a room by its code (the link people share, SPEC §4.2). */
export function AppRoutes() {
  return (
    <Routes>
      <Route path={LOBBY_PATH} element={<LobbyPage />} />
      <Route path={ROOM_PATH} element={<RoomPage />} />
      <Route path={ANY_PATH} element={<NotFound />} />
    </Routes>
  );
}

export function App() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}
