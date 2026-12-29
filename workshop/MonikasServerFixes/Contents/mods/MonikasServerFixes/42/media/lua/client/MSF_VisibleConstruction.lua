-- Visible Construction подписывается на OnDoTileBuilding2, а в 42.23 это событие называется OnDoTileBuilding_Keyboard.
if not Events.OnDoTileBuilding2 then
    Events.OnDoTileBuilding2 = Events.OnDoTileBuilding_Keyboard
end
